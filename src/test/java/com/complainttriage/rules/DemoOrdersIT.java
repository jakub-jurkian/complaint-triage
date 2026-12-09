package com.complainttriage.rules;

import static com.complainttriage.ai.Category.DAMAGED;
import static com.complainttriage.ai.Category.DELIVERY;
import static com.complainttriage.ai.Category.OTHER;
import static com.complainttriage.ai.Urgency.HIGH;
import static com.complainttriage.ai.Urgency.NORMAL;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.complainttriage.ai.Category;
import com.complainttriage.ai.Language;
import com.complainttriage.ai.TriageResult;
import com.complainttriage.ai.Urgency;
import com.complainttriage.order.OrderFacts;
import com.complainttriage.order.OrderFactsQuery;

/** The demo orders listed in the README reach the routes of the example decisions on the clock date. */
@SpringBootTest
@Testcontainers
class DemoOrdersIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    static final Clock CLOCK_DATE = Clock.fixed(Instant.parse("2018-04-01T00:00:00Z"), ZoneOffset.UTC);

    @Autowired
    JdbcClient jdbc;

    @Autowired
    DecisionRules rules;

    OrderFactsQuery query;

    @BeforeEach
    void setUp() {
        query = new OrderFactsQuery(jdbc, CLOCK_DATE);
    }

    @Test
    void whereIsMyParcelInTransitGetsAnAutomaticReply() {
        var facts = facts("05b45bd050b8c16805abca656246149b");

        assertThat(facts.delayDays()).isEqualTo(-2);
        assertThat(rules.decide(triage(DELIVERY, NORMAL, false), facts).route()).isEqualTo(Route.AUTOMATIC_REPLY);
    }

    @Test
    void whereIsMyParcelDeliveredThreeDaysAgoGoesToAnAgent() {
        var facts = facts("0005a1a1728c9d785b8e2b08b904576c");

        assertThat(facts.delivered()).isTrue();
        assertThat(rules.decide(triage(DELIVERY, NORMAL, false), facts).route()).isEqualTo(Route.AGENT);
    }

    @Test
    void nineDaysLateGoesToAnAgentWithHighPriority() {
        var facts = facts("05095322e4f3619255e9450335966c33");

        assertThat(facts.delayDays()).isEqualTo(9);
        assertThat(rules.decide(triage(DELIVERY, HIGH, false), facts))
                .returns(Route.AGENT, Decision::route)
                .returns(HIGH, Decision::priority);
    }

    @Test
    void damagedHighValueOrderGoesToASeniorAgent() {
        var facts = facts("833aeeba583417aa644a7c311e6b5bd8");

        assertThat(rules.decide(triage(DAMAGED, NORMAL, false), facts).route()).isEqualTo(Route.SENIOR_AGENT);
    }

    @Test
    void seededCustomerWithALegalThreatGoesToTheTeamLead() {
        var facts = facts("000e63d38ae8c00bbcb5a30573b99628");

        assertThat(facts.earlierComplaints()).isEqualTo(2);
        assertThat(rules.decide(triage(OTHER, NORMAL, true), facts).route()).isEqualTo(Route.TEAM_LEAD);
    }

    @Test
    void fallbackForTheSeededCustomerGoesToTheTeamLead() {
        var facts = facts("000e63d38ae8c00bbcb5a30573b99628");

        assertThat(rules.decide(TriageResult.FALLBACK, facts).route()).isEqualTo(Route.TEAM_LEAD);
    }

    @Test
    void fallbackForAnOrdinaryOrderGoesToAnAgent() {
        var facts = facts("00229e4e43f7a7e0b9dd819ad43268d3");

        assertThat(rules.decide(TriageResult.FALLBACK, facts).route()).isEqualTo(Route.AGENT);
    }

    private OrderFacts facts(String orderId) {
        return query.find(orderId).orElseThrow();
    }

    private static TriageResult triage(Category category, Urgency urgency, boolean legalThreat) {
        return new TriageResult(category, urgency, legalThreat, Language.EN, "Summary.");
    }
}
