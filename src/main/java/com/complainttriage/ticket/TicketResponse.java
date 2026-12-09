package com.complainttriage.ticket;

import com.complainttriage.ai.Category;
import com.complainttriage.ai.Urgency;
import com.complainttriage.rules.Route;

/**
 * The triaged ticket. {@code category} and {@code summary} are empty after a fallback,
 * {@code reply} when there is none.
 */
public record TicketResponse(
        Long id,
        TicketStatus status,
        Route route,
        Urgency priority,
        Category category,
        String summary,
        String reply,
        String justification) {

    static TicketResponse of(Ticket ticket) {
        return new TicketResponse(ticket.getId(), ticket.getStatus(), ticket.getRoute(), ticket.getPriority(),
                ticket.getCategory(), ticket.getSummary(), ticket.getReply(), ticket.getJustification());
    }
}
