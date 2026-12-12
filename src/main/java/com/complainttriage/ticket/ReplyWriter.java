package com.complainttriage.ticket;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.complainttriage.ai.ReplyDrafter;
import com.complainttriage.ai.TriageResult;
import com.complainttriage.order.OrderFacts;
import com.complainttriage.rules.Decision;
import com.complainttriage.rules.ReplyTemplates;
import com.complainttriage.rules.Route;

/**
 * Step 6: the automatic reply comes from a template; for routes handled by people the model drafts one.
 * A failed draft gives no reply and never changes the route.
 */
@Component
public class ReplyWriter {

    private static final Logger log = LoggerFactory.getLogger(ReplyWriter.class);

    private final ReplyTemplates templates;
    private final ReplyDrafter drafter;

    public ReplyWriter(ReplyTemplates templates, ReplyDrafter drafter) {
        this.templates = templates;
        this.drafter = drafter;
    }

    /** @return the reply, or empty when the draft failed */
    public Optional<String> write(String message, TriageResult triage, OrderFacts facts, Decision decision) {
        if (decision.route() == Route.AUTOMATIC_REPLY) {
            return Optional.of(templates.automaticReply(triage.language(), facts.estimatedDeliveryDate()));
        }
        try {
            return Optional.ofNullable(drafter.draft(message, facts, decision.route(), triage.language()))
                    .filter(draft -> !draft.isBlank());
        } catch (RuntimeException e) {
            log.warn("Draft reply failed, the ticket is stored without one", e);
            return Optional.empty();
        }
    }
}
