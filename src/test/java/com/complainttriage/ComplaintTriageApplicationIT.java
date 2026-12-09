package com.complainttriage;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(properties = "triage.alert.discord-webhook-url=")
@Testcontainers
class ComplaintTriageApplicationIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TriageProperties properties;

    @Autowired
    Clock clock;

    @Test
    void flywayCreatesTicketsTable() {
        Integer tables = jdbc.sql("select count(*) from information_schema.tables where table_name = 'tickets'")
                .query(Integer.class)
                .single();

        assertThat(tables).isEqualTo(1);
    }

    @Test
    void triagePropertiesHaveDefaults() {
        assertThat(properties.lateDaysHighPriority()).isEqualTo(7);
        assertThat(properties.alert().timeout()).isEqualTo(Duration.ofSeconds(3));
        assertThat(properties.alert().discordWebhookUrl()).isEmpty();
    }

    @Test
    void clockStartsAtTheClockDate() {
        assertThat(LocalDate.now(clock)).isEqualTo(LocalDate.of(2018, 4, 1));
    }
}
