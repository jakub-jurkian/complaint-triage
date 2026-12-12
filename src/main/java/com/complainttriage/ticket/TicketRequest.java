package com.complainttriage.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A complaint about an Olist order. */
public record TicketRequest(
        @NotBlank @Size(max = 32) String orderId,
        @NotBlank @Size(max = 2000) String message) {
}
