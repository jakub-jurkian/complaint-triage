package com.complainttriage.alert;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.complainttriage.TriageProperties;

/**
 * Sends a short alert to the team's Discord channel. Without a configured webhook the alert is only logged.
 * A failing webhook is logged and never breaks the caller.
 */
@Component
public class DiscordNotifier {

    private static final Logger log = LoggerFactory.getLogger(DiscordNotifier.class);

    private final String webhookUrl;
    private final RestClient restClient;

    public DiscordNotifier(TriageProperties properties) {
        this.webhookUrl = properties.alert().discordWebhookUrl();
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.alert().timeout());
        requestFactory.setReadTimeout(properties.alert().timeout());
        this.restClient = RestClient.builder().requestFactory(requestFactory).build();
    }

    public void alert(String text) {
        if (!StringUtils.hasText(webhookUrl)) {
            log.info("Alert (no Discord webhook configured): {}", text);
            return;
        }
        try {
            restClient.post()
                    .uri(webhookUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("content", text))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException e) {
            // Only the root cause: the exception message would contain the webhook URL, which is a secret
            log.warn("Discord alert failed ({}): {}", NestedExceptionUtils.getMostSpecificCause(e), text);
        }
    }
}
