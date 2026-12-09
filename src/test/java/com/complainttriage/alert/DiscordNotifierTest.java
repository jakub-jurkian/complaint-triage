package com.complainttriage.alert;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.complainttriage.TriageProperties;
import com.sun.net.httpserver.HttpServer;

class DiscordNotifierTest {

    static DiscordNotifier notifier(String webhookUrl) {
        return new DiscordNotifier(new TriageProperties(LocalDate.of(2018, 4, 1), new BigDecimal("1000"), 7,
                new TriageProperties.Alert(webhookUrl, Duration.ofSeconds(1))));
    }

    @Test
    void withoutAWebhookTheAlertIsOnlyLogged() {
        assertThatNoException().isThrownBy(() -> notifier("").alert("Ticket 1: TEAM_LEAD"));
    }

    @Test
    void unreachableWebhookDoesNotThrow() {
        assertThatNoException().isThrownBy(() -> notifier("http://127.0.0.1:9/hook").alert("Ticket 1: TEAM_LEAD"));
    }

    @Test
    void postsTheAlertAsDiscordContent() throws Exception {
        var body = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", exchange -> {
            body.set(new String(exchange.getRequestBody().readAllBytes(), UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
        try {
            notifier("http://127.0.0.1:" + server.getAddress().getPort() + "/hook").alert("Ticket 1: TEAM_LEAD");
        } finally {
            server.stop(0);
        }

        assertThat(body.get()).isEqualTo("{\"content\":\"Ticket 1: TEAM_LEAD\"}");
    }
}
