package com.complainttriage.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs against the Olist subset loaded by Flyway; expected values were computed from the CSV files. */
@SpringBootTest
@Testcontainers
class OrderFactsQueryIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    static final Clock CLOCK_DATE = Clock.fixed(Instant.parse("2018-04-01T00:00:00Z"), ZoneOffset.UTC);

    @Autowired
    JdbcClient jdbc;

    OrderFactsQuery query;

    @BeforeEach
    void setUp() {
        query = new OrderFactsQuery(jdbc, CLOCK_DATE);
        jdbc.sql("delete from tickets").update();
    }

    @Test
    void migrationLoadsTheWholeSubset() {
        assertThat(count("olist_orders")).isEqualTo(13_538);
        assertThat(count("olist_customers")).isEqualTo(13_538);
        assertThat(count("olist_order_items")).isEqualTo(15_524);
        assertThat(count("olist_order_payments")).isEqualTo(14_022);
        assertThat(count("olist_order_reviews")).isEqualTo(13_522);
    }

    @Test
    void orderDeliveredBeforeTheClockDate() {
        assertThat(query.find("000e562887b1f2006d75e0be9558292e")).contains(
                new OrderFacts(new BigDecimal("41.11"), true, LocalDate.of(2018, 3, 19), -7, 0));
    }

    @Test
    void orderDeliveredAfterTheClockDateIsInTransitToday() {
        assertThat(query.find("001b76dd48a5b1eee3e87778daa40df8")).contains(
                new OrderFacts(new BigDecimal("95.00"), false, LocalDate.of(2018, 4, 27), -26, 0));
    }

    @Test
    void lateOrderInTransit() {
        assertThat(query.find("01bc343311e5b8090b64d6ab287a5cf0")).contains(
                new OrderFacts(new BigDecimal("74.18"), false, LocalDate.of(2018, 3, 22), 10, 0));
    }

    @Test
    void orderPurchasedAfterTheClockDateIsUnknown() {
        assertThat(query.find("001427c0ec99cf8af737bd88e92fd444")).isEmpty();
    }

    @Test
    void unknownOrderIdReturnsNothing() {
        assertThat(query.find("no-such-order")).isEmpty();
    }

    @Test
    void earlierComplaintsAreCountedAcrossOrdersOfTheSameCustomer() {
        // Two orders of the same customer_unique_id, each with its own customer_id
        ticket("25ce3a22fa2537206c22c8bef4f9b593");
        // A different customer
        ticket("000e562887b1f2006d75e0be9558292e");

        assertThat(query.find("62ec63f37c8ed14ce3dba43a02721f5e"))
                .hasValueSatisfying(facts -> assertThat(facts.earlierComplaints()).isEqualTo(1));
    }

    private int count(String table) {
        return jdbc.sql("select count(*) from " + table).query(Integer.class).single();
    }

    private void ticket(String orderId) {
        jdbc.sql("insert into tickets (order_id, message, status, created_at) values (?, 'Where is it?', 'NEW', now())")
                .param(orderId)
                .update();
    }
}
