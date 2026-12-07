package com.complainttriage.rules;

import com.complainttriage.ai.Urgency;

/** Result of the decision rules: the route, the priority and why. */
public record Decision(Route route, Urgency priority, String justification) {
}
