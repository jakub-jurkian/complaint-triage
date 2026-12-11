package com.complainttriage.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import com.complainttriage.ai.Category;
import com.complainttriage.ai.Language;
import com.complainttriage.ai.TriageResult;
import com.complainttriage.ai.Urgency;
import com.complainttriage.alert.DiscordNotifier;
import com.complainttriage.rules.Decision;
import com.complainttriage.rules.Route;

/** Which tickets alert the team: team lead, senior agent and every fallback, after the ticket is stored. */
class DecisionRecorderTest {

    static final TriageResult TRIAGE =
            new TriageResult(Category.DAMAGED, Urgency.NORMAL, false, Language.EN, "Arrived broken.");

    TicketRepository tickets;
    DiscordNotifier notifier;
    DecisionRecorder recorder;

    @BeforeEach
    void setUp() {
        tickets = mock(TicketRepository.class);
        when(tickets.save(any())).thenAnswer(call -> call.getArgument(0));
        var transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        notifier = mock(DiscordNotifier.class);
        recorder = new DecisionRecorder(tickets, new TransactionTemplate(transactionManager), notifier);
    }

    static Ticket ticket() {
        return new Ticket("05b45bd050b8c16805abca656246149b", "It arrived broken.", Instant.parse("2018-04-01T10:00:00Z"));
    }

    static Decision decision(Route route) {
        return new Decision(route, Urgency.NORMAL, "Because of the rules.");
    }

    @ParameterizedTest
    @CsvSource({"TEAM_LEAD, true", "SENIOR_AGENT, true", "AGENT, false", "AUTOMATIC_REPLY, false"})
    void triagedTicketAlertsOnlyForTheTeamLeadAndTheSeniorAgent(Route route, boolean alerts) {
        var response = recorder.record(ticket(), Optional.of(TRIAGE), decision(route), Optional.of("A reply."));

        assertThat(response.status()).isEqualTo(TicketStatus.TRIAGED);
        if (alerts) {
            verify(notifier).alert(contains(route + ", priority NORMAL, TRIAGED"));
        } else {
            verify(notifier, never()).alert(anyString());
        }
    }

    @ParameterizedTest
    @CsvSource({"TEAM_LEAD", "SENIOR_AGENT", "AGENT"})
    void everyFallbackAlerts(Route route) {
        var response = recorder.record(ticket(), Optional.empty(), decision(route), Optional.empty());

        assertThat(response.status()).isEqualTo(TicketStatus.FALLBACK);
        verify(notifier).alert(contains(route + ", priority NORMAL, FALLBACK. " + DecisionRecorder.FALLBACK_NOTE));
    }

    @Test
    void alertIsSentAfterTheTicketIsStored() {
        recorder.record(ticket(), Optional.of(TRIAGE), decision(Route.TEAM_LEAD), Optional.of("A reply."));

        var order = inOrder(tickets, notifier);
        order.verify(tickets).save(any());
        order.verify(notifier).alert(anyString());
    }
}
