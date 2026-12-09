package com.complainttriage.ticket;

import java.time.Instant;

import com.complainttriage.ai.Category;
import com.complainttriage.ai.Language;
import com.complainttriage.ai.TriageResult;
import com.complainttriage.ai.Urgency;
import com.complainttriage.rules.Decision;
import com.complainttriage.rules.Route;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One complaint: the request, then the classification and the decision once it is triaged. */
@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String orderId;
    private String message;

    @Enumerated(EnumType.STRING)
    private TicketStatus status;

    @Enumerated(EnumType.STRING)
    private Category category;

    @Enumerated(EnumType.STRING)
    private Urgency urgency;

    private Boolean legalThreat;

    @Enumerated(EnumType.STRING)
    private Language language;

    private String summary;

    @Enumerated(EnumType.STRING)
    private Route route;

    @Enumerated(EnumType.STRING)
    private Urgency priority;

    private String justification;
    private String reply;
    private Instant createdAt;

    protected Ticket() {
    }

    Ticket(String orderId, String message, Instant createdAt) {
        this.orderId = orderId;
        this.message = message;
        this.status = TicketStatus.NEW;
        this.createdAt = createdAt;
    }

    /** @param triage the classification, or {@code null} after a fallback */
    void triaged(TicketStatus status, TriageResult triage, Decision decision, String justification, String reply) {
        this.status = status;
        if (triage != null) {
            this.category = triage.category();
            this.urgency = triage.urgency();
            this.legalThreat = triage.legalThreat();
            this.language = triage.language();
            this.summary = triage.summary();
        }
        this.route = decision.route();
        this.priority = decision.priority();
        this.justification = justification;
        this.reply = reply;
    }

    public Long getId() {
        return id;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getMessage() {
        return message;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public Category getCategory() {
        return category;
    }

    public String getSummary() {
        return summary;
    }

    public Route getRoute() {
        return route;
    }

    public Urgency getPriority() {
        return priority;
    }

    public String getJustification() {
        return justification;
    }

    public String getReply() {
        return reply;
    }
}
