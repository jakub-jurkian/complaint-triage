package com.complainttriage.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.complainttriage.ai.Category;
import com.complainttriage.ai.StubChatModel;
import com.complainttriage.ai.Urgency;
import com.complainttriage.rules.Route;

/**
 * The whole pipeline over HTTP on the stub model and the Olist subset, with a Discord webhook that cannot be reached.
 * Demo orders as in the README; facts on 2018-04-01, the configured clock date.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.ai.model.chat=none",
        "triage.alert.discord-webhook-url=http://127.0.0.1:9/hook"})
@Testcontainers
class TicketControllerIT {

    static final String IN_TRANSIT = "05b45bd050b8c16805abca656246149b";
    static final String NINE_DAYS_LATE = "05095322e4f3619255e9450335966c33";
    static final String DELIVERED = "0005a1a1728c9d785b8e2b08b904576c";
    static final String HIGH_VALUE = "833aeeba583417aa644a7c311e6b5bd8";
    static final String SEEDED_CUSTOMER = "000e63d38ae8c00bbcb5a30573b99628";

    static final String DELIVERY_NORMAL = """
            {"category": "DELIVERY", "urgency": "NORMAL", "legalThreat": false, "language": "EN",
             "summary": "Asks where the parcel is."}
            """;
    static final String DELIVERY_HIGH = """
            {"category": "DELIVERY", "urgency": "HIGH", "legalThreat": false, "language": "EN",
             "summary": "The order is a week late."}
            """;
    static final String DAMAGED_NORMAL = """
            {"category": "DAMAGED", "urgency": "NORMAL", "legalThreat": false, "language": "EN",
             "summary": "The product arrived damaged; the customer wants a refund."}
            """;

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    /** The model of the current test; every call records whether a database transaction was open. */
    static ChatModel model;
    static final List<Boolean> transactionDuringModelCall = new ArrayList<>();

    @TestConfiguration
    static class StubModel {

        @Bean
        ChatModel chatModel() {
            return new ChatModel() {
                @Override
                public ChatResponse call(Prompt prompt) {
                    transactionDuringModelCall.add(TransactionSynchronizationManager.isActualTransactionActive());
                    return model.call(prompt);
                }
            };
        }
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcClient jdbc;

    RestTestClient client;

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
        jdbc.sql("delete from tickets where message not like '[DEMO]%'").update();
        transactionDuringModelCall.clear();
    }

    @Test
    void deliveryQuestionInTransitGetsTheTemplateReply() {
        model = new StubChatModel(DELIVERY_NORMAL);

        var ticket = submit(IN_TRANSIT, "Where is my parcel?");

        assertThat(ticket.status()).isEqualTo(TicketStatus.TRIAGED);
        assertThat(ticket.route()).isEqualTo(Route.AUTOMATIC_REPLY);
        assertThat(ticket.priority()).isEqualTo(Urgency.NORMAL);
        assertThat(ticket.category()).isEqualTo(Category.DELIVERY);
        assertThat(ticket.summary()).isEqualTo("Asks where the parcel is.");
        assertThat(ticket.reply()).contains("3 April 2018");
        assertThat(stored(ticket.id()))
                .containsEntry("status", "TRIAGED")
                .containsEntry("route", "AUTOMATIC_REPLY")
                .containsEntry("reply", ticket.reply());
        assertThat(transactionDuringModelCall).containsExactly(false);
    }

    @Test
    void lateOrderGoesToAnAgentWithHighPriorityAndAModelDraft() {
        model = new StubChatModel(DELIVERY_HIGH, "We are sorry for the delay and are checking with the carrier.");

        var ticket = submit(NINE_DAYS_LATE, "A week has passed and nothing!!!");

        assertThat(ticket.route()).isEqualTo(Route.AGENT);
        assertThat(ticket.priority()).isEqualTo(Urgency.HIGH);
        assertThat(ticket.reply()).isEqualTo("We are sorry for the delay and are checking with the carrier.");
        assertThat(ticket.justification()).contains("9 days late");
        assertThat(transactionDuringModelCall).containsExactly(false, false);
    }

    @Test
    void highValueOrderGoesToASeniorAgentWithAModelDraft() {
        model = new StubChatModel(DAMAGED_NORMAL, "We are sorry the product arrived damaged and are looking into it.");

        var ticket = submit(HIGH_VALUE, "It arrived damaged, I want a refund");

        assertThat(ticket.status()).isEqualTo(TicketStatus.TRIAGED);
        assertThat(ticket.route()).isEqualTo(Route.SENIOR_AGENT);
        assertThat(ticket.priority()).isEqualTo(Urgency.NORMAL);
        assertThat(ticket.category()).isEqualTo(Category.DAMAGED);
        assertThat(ticket.reply()).isEqualTo("We are sorry the product arrived damaged and are looking into it.");
        assertThat(ticket.justification()).contains("2384.50 BRL", "above the 1000 BRL threshold");
        assertThat(stored(ticket.id())).containsEntry("route", "SENIOR_AGENT");
    }

    @Test
    void failedDraftKeepsTheRouteAndStoresNoReply() {
        var classifier = new StubChatModel(DELIVERY_NORMAL);
        model = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                if (classifier.prompts().isEmpty()) {
                    return classifier.call(prompt);
                }
                throw new IllegalStateException("Model unavailable");
            }
        };

        var ticket = submit(DELIVERED, "Where is my parcel?");

        assertThat(ticket.status()).isEqualTo(TicketStatus.TRIAGED);
        assertThat(ticket.route()).isEqualTo(Route.AGENT);
        assertThat(ticket.reply()).isNull();
        assertThat(ticket.justification()).contains("already delivered").endsWith(DecisionRecorder.NO_DRAFT_NOTE);
        assertThat(stored(ticket.id())).containsEntry("reply", null);
    }

    @Test
    void fallbackStillAppliesTheRulesAndIsStoredWhileDiscordIsUnreachable() {
        model = new StubChatModel("Sorry, I cannot classify this complaint.");

        var ticket = submit(SEEDED_CUSTOMER, "Third time the same thing, I'm going to the ombudsman.");

        assertThat(ticket.status()).isEqualTo(TicketStatus.FALLBACK);
        assertThat(ticket.route()).isEqualTo(Route.TEAM_LEAD);
        assertThat(ticket.priority()).isEqualTo(Urgency.HIGH);
        assertThat(ticket.category()).isNull();
        assertThat(ticket.reply()).isNull();
        assertThat(ticket.justification()).startsWith(DecisionRecorder.FALLBACK_NOTE).contains("2 earlier complaints");
        assertThat(stored(ticket.id()))
                .containsEntry("status", "FALLBACK")
                .containsEntry("route", "TEAM_LEAD")
                .containsEntry("category", null);
    }

    @Test
    void unknownOrderReturns404WithoutStoringOrCallingTheModel() {
        var stub = new StubChatModel(DELIVERY_NORMAL);
        model = stub;

        client.post().uri("/tickets")
                .body(Map.of("orderId", "no-such-order", "message", "Where is my parcel?"))
                .exchange()
                .expectStatus().isNotFound();

        assertThat(nonDemoTickets()).isZero();
        assertThat(stub.prompts()).isEmpty();
    }

    @Test
    void blankMessageIsRejected() {
        model = new StubChatModel(DELIVERY_NORMAL);

        client.post().uri("/tickets")
                .body(Map.of("orderId", IN_TRANSIT, "message", " "))
                .exchange()
                .expectStatus().isBadRequest();

        assertThat(nonDemoTickets()).isZero();
    }

    private TicketResponse submit(String orderId, String message) {
        return client.post().uri("/tickets")
                .body(Map.of("orderId", orderId, "message", message))
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.CREATED)
                .expectBody(TicketResponse.class)
                .returnResult()
                .getResponseBody();
    }

    private Map<String, Object> stored(Long id) {
        return jdbc.sql("select status, route, category, reply from tickets where id = ?")
                .param(id)
                .query()
                .singleRow();
    }

    private int nonDemoTickets() {
        return jdbc.sql("select count(*) from tickets where message not like '[DEMO]%'").query(Integer.class).single();
    }
}
