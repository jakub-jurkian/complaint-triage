package com.complainttriage.rules;

import static com.complainttriage.ai.Category.DELIVERY;
import static com.complainttriage.ai.Urgency.HIGH;

import org.springframework.stereotype.Component;

import com.complainttriage.TriageProperties;
import com.complainttriage.ai.TriageResult;
import com.complainttriage.ai.Urgency;
import com.complainttriage.order.OrderFacts;

/**
 * Step 5: decides the route and the priority from the classification and the order facts.
 * The rules of docs/PROJECT.md, section 3, are checked in order; the first that matches decides.
 */
@Component
public class DecisionRules {

    private final TriageProperties properties;

    public DecisionRules(TriageProperties properties) {
        this.properties = properties;
    }

    public Decision decide(TriageResult triage, OrderFacts facts) {
        boolean legalThreat = Boolean.TRUE.equals(triage.legalThreat());
        Route route;
        String justification;

        if (legalThreat || facts.earlierComplaints() >= 2) {
            route = Route.TEAM_LEAD;
            justification = legalThreat
                    ? "Team lead: the customer mentions a legal threat."
                    : "Team lead: the customer has " + count(facts.earlierComplaints(), "earlier complaint") + ".";
        } else if (facts.orderValue().compareTo(properties.highValueThreshold()) > 0) {
            route = Route.SENIOR_AGENT;
            justification = "Senior agent: order value " + facts.orderValue().toPlainString()
                    + " BRL is above the " + properties.highValueThreshold().toPlainString() + " BRL threshold.";
        } else if (triage.category() == DELIVERY && !facts.delivered() && facts.delayDays() <= 0
                && triage.urgency() != HIGH && facts.earlierComplaints() == 0) {
            route = Route.AUTOMATIC_REPLY;
            justification = "Automatic reply: delivery question about an order in transit that is not late.";
        } else {
            route = Route.AGENT;
            justification = "Agent: " + whyNotAutomatic(triage, facts);
        }

        Urgency priority = triage.urgency();
        if (route == Route.TEAM_LEAD) {
            priority = HIGH;
        } else if (priority != HIGH && facts.delayDays() > properties.lateDaysHighPriority()) {
            priority = HIGH;
            justification += " Priority HIGH: late by more than "
                    + count(properties.lateDaysHighPriority(), "day") + ".";
        }
        return new Decision(route, priority, justification);
    }

    /** The first condition of the automatic-reply rule that the case does not meet. */
    private static String whyNotAutomatic(TriageResult triage, OrderFacts facts) {
        if (triage.category() != DELIVERY) {
            return "category " + triage.category() + " needs a person.";
        }
        if (facts.delivered()) {
            return "delivery question about an order that is already delivered (possible lost parcel).";
        }
        if (facts.delayDays() > 0) {
            return "the delivery is " + count(facts.delayDays(), "day") + " late.";
        }
        if (triage.urgency() == HIGH) {
            return "the message is urgent.";
        }
        return "the customer has " + count(facts.earlierComplaints(), "earlier complaint") + ".";
    }

    private static String count(int n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }
}
