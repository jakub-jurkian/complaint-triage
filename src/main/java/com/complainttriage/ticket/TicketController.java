package com.complainttriage.ticket;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
public class TicketController {

    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    /** Triages a complaint: 201 with the decision, 404 when the order is unknown, 400 for an invalid request. */
    @PostMapping("/tickets")
    public ResponseEntity<TicketResponse> submit(@Valid @RequestBody TicketRequest request) {
        return service.submit(request)
                .map(ticket -> ResponseEntity.status(HttpStatus.CREATED).body(ticket))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
