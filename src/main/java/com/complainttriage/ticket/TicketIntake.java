package com.complainttriage.ticket;

import java.time.Clock;

import org.springframework.stereotype.Component;

/**
 * Step 2: stores the request as a {@code NEW} ticket. It runs after the order facts were read,
 * so the current ticket is never counted as an earlier complaint.
 */
@Component
public class TicketIntake {

    private final TicketRepository tickets;
    private final Clock clock;

    public TicketIntake(TicketRepository tickets, Clock clock) {
        this.tickets = tickets;
        this.clock = clock;
    }

    public Ticket store(TicketRequest request) {
        return tickets.save(new Ticket(request.orderId(), request.message(), clock.instant()));
    }
}
