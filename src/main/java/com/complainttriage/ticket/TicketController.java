package com.complainttriage.ticket;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;

@RestController
public class TicketController {

    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    /**
     * Triages a complaint: 201 with the decision, 404 when the order is unknown, 400 for an invalid request.
     * The Swagger UI examples are the demo orders of the README, one per example decision.
     */
    @PostMapping("/tickets")
    @ApiResponse(responseCode = "201", description = "Triaged; the decision is stored")
    @ApiResponse(responseCode = "400", description = "Empty or too long orderId or message; nothing is stored",
            content = @Content)
    @ApiResponse(responseCode = "404", description = "Unknown or not yet purchased order; nothing is stored",
            content = @Content)
    public ResponseEntity<TicketResponse> submit(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(examples = {
                    @ExampleObject(name = "Automatic reply",
                            summary = "Automatic reply: in transit, due in 2 days", value = """
                            {"orderId": "05b45bd050b8c16805abca656246149b",
                             "message": "Where is my parcel?"}"""),
                    @ExampleObject(name = "Agent",
                            summary = "Agent: delivered 3 days ago, possible lost parcel", value = """
                            {"orderId": "0005a1a1728c9d785b8e2b08b904576c",
                             "message": "Where is my parcel?"}"""),
                    @ExampleObject(name = "Agent, priority HIGH",
                            summary = "Agent, priority HIGH: 9 days late", value = """
                            {"orderId": "05095322e4f3619255e9450335966c33",
                             "message": "A week has passed and nothing!!!"}"""),
                    @ExampleObject(name = "Senior agent",
                            summary = "Senior agent: order worth 2,384.50 BRL", value = """
                            {"orderId": "833aeeba583417aa644a7c311e6b5bd8",
                             "message": "It arrived damaged, I want a refund"}"""),
                    @ExampleObject(name = "Team lead",
                            summary = "Team lead: 2 earlier complaints; chaos profile: fallback to the team lead",
                            value = """
                            {"orderId": "000e63d38ae8c00bbcb5a30573b99628",
                             "message": "Third time the same thing, I'm going to the ombudsman."}"""),
                    @ExampleObject(name = "Fallback: agent",
                            summary = "Fallback, agent: ordinary order in transit; needs the chaos profile",
                            value = """
                            {"orderId": "00229e4e43f7a7e0b9dd819ad43268d3",
                             "message": "Where is my parcel?"}""")}))
            @Valid @RequestBody TicketRequest request) {
        return service.submit(request)
                .map(ticket -> ResponseEntity.status(HttpStatus.CREATED).body(ticket))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
