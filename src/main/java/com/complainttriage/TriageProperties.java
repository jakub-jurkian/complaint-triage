package com.complainttriage;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Own settings of the application, under the {@code triage} prefix.
 *
 * @param clockDate             start date of the application clock ("today")
 * @param highValueThreshold    order value in BRL above which a ticket goes to a senior agent
 * @param lateDaysHighPriority  delay in days above which the priority is HIGH
 * @param alert                 Discord alert settings
 */
@ConfigurationProperties(prefix = "triage")
public record TriageProperties(
        LocalDate clockDate,
        BigDecimal highValueThreshold,
        @DefaultValue("7") int lateDaysHighPriority,
        @DefaultValue Alert alert) {

    /**
     * @param discordWebhookUrl Discord webhook; empty means alerts are only logged
     * @param timeout           timeout of the webhook call
     */
    public record Alert(String discordWebhookUrl, @DefaultValue("3s") Duration timeout) {
    }
}
