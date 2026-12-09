package com.complainttriage.ticket;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.complainttriage.ai.TriageResult;
import com.complainttriage.alert.DiscordNotifier;
import com.complainttriage.rules.Decision;
import com.complainttriage.rules.Route;

/**
 * Step 7: stores the classification and the decision in one short transaction, then alerts the team
 * for the team lead, the senior agent and every fallback. The alert runs after the commit.
 */
@Component
public class DecisionRecorder {

    static final String FALLBACK_NOTE = "Fallback: the model gave no valid classification. ";
    static final String NO_DRAFT_NOTE = " No draft reply: the model call failed.";

    private final TicketRepository tickets;
    private final TransactionTemplate transaction;
    private final DiscordNotifier notifier;

    public DecisionRecorder(TicketRepository tickets, TransactionTemplate transaction, DiscordNotifier notifier) {
        this.tickets = tickets;
        this.transaction = transaction;
        this.notifier = notifier;
    }

    /** @param triage empty after a fallback; {@code reply} is then empty too */
    public TicketResponse record(Ticket ticket, Optional<TriageResult> triage, Decision decision,
                                 Optional<String> reply) {
        TicketStatus status = triage.isPresent() ? TicketStatus.TRIAGED : TicketStatus.FALLBACK;
        String justification = justification(triage, decision, reply);

        Ticket saved = transaction.execute(tx -> {
            ticket.triaged(status, triage.orElse(null), decision, justification, reply.orElse(null));
            return tickets.save(ticket);
        });

        if (status == TicketStatus.FALLBACK || decision.route() == Route.TEAM_LEAD
                || decision.route() == Route.SENIOR_AGENT) {
            notifier.alert("Ticket " + saved.getId() + " for order " + saved.getOrderId() + ": "
                    + decision.route() + ", priority " + decision.priority() + ", " + status + ". " + justification);
        }
        return TicketResponse.of(saved);
    }

    private static String justification(Optional<TriageResult> triage, Decision decision, Optional<String> reply) {
        if (triage.isEmpty()) {
            return FALLBACK_NOTE + decision.justification();
        }
        return reply.isEmpty() ? decision.justification() + NO_DRAFT_NOTE : decision.justification();
    }
}
