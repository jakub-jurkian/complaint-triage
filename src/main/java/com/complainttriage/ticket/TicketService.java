package com.complainttriage.ticket;

import java.util.Optional;

import org.springframework.stereotype.Service;

import com.complainttriage.ai.TriageResult;
import com.complainttriage.ai.TriageValidator;
import com.complainttriage.order.OrderFacts;
import com.complainttriage.order.OrderFactsQuery;
import com.complainttriage.rules.Decision;
import com.complainttriage.rules.DecisionRules;

/**
 * Runs the seven steps of docs/PROJECT.md, section 3, in order. It has no transaction of its own,
 * so the model calls never hold a database connection.
 */
@Service
public class TicketService {

    private final OrderFactsQuery orderFacts;
    private final TicketIntake intake;
    private final TriageValidator validator;
    private final DecisionRules rules;
    private final ReplyWriter replyWriter;
    private final DecisionRecorder recorder;

    public TicketService(OrderFactsQuery orderFacts, TicketIntake intake, TriageValidator validator,
                         DecisionRules rules, ReplyWriter replyWriter, DecisionRecorder recorder) {
        this.orderFacts = orderFacts;
        this.intake = intake;
        this.validator = validator;
        this.rules = rules;
        this.replyWriter = replyWriter;
        this.recorder = recorder;
    }

    /** @return the triaged ticket, or empty when the order is unknown; nothing is stored then */
    public Optional<TicketResponse> submit(TicketRequest request) {
        Optional<OrderFacts> facts = orderFacts.find(request.orderId());
        if (facts.isEmpty()) {
            return Optional.empty();
        }
        Ticket ticket = intake.store(request);
        Optional<TriageResult> triage = validator.classify(request.message());
        Decision decision = rules.decide(triage.orElse(TriageResult.FALLBACK), facts.get());
        Optional<String> reply = triage.flatMap(t -> replyWriter.write(request.message(), t, facts.get(), decision));
        return Optional.of(recorder.record(ticket, triage, decision, reply));
    }
}
