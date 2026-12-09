package com.complainttriage.order;

import static java.time.temporal.ChronoUnit.DAYS;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Step 1: reads the facts of an order from the read-only Olist tables, relative to the application clock.
 * Orders purchased after today do not exist yet. Olist's {@code order_status} is not used,
 * because it shows the final state of the order.
 */
@Component
public class OrderFactsQuery {

    private static final String SQL = """
            select (select sum(p.payment_value) from olist_order_payments p where p.order_id = o.order_id) as order_value,
                   o.order_delivered_customer_date::date as delivery_date,
                   o.order_estimated_delivery_date::date as estimated_date,
                   (select count(*)
                      from tickets t
                      join olist_orders earlier on earlier.order_id = t.order_id
                      join olist_customers same on same.customer_id = earlier.customer_id
                     where same.customer_unique_id = c.customer_unique_id) as earlier_complaints
              from olist_orders o
              join olist_customers c on c.customer_id = o.customer_id
             where o.order_id = :orderId
               and o.order_purchase_timestamp::date <= :today
            """;

    private final JdbcClient jdbc;
    private final Clock clock;

    public OrderFactsQuery(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** @return the facts, or empty when the order is unknown or purchased after today */
    public Optional<OrderFacts> find(String orderId) {
        LocalDate today = LocalDate.now(clock);
        return jdbc.sql(SQL)
                .param("orderId", orderId)
                .param("today", today)
                .query((rs, row) -> facts(
                        rs.getBigDecimal("order_value"),
                        rs.getObject("delivery_date", LocalDate.class),
                        rs.getObject("estimated_date", LocalDate.class),
                        rs.getInt("earlier_complaints"),
                        today))
                .optional();
    }

    /** Delivered means a delivery date not after today; the delay is negative while there are days left. */
    static OrderFacts facts(BigDecimal value, LocalDate deliveryDate, LocalDate estimatedDate,
                            int earlierComplaints, LocalDate today) {
        boolean delivered = deliveryDate != null && !deliveryDate.isAfter(today);
        int delayDays = (int) DAYS.between(estimatedDate, delivered ? deliveryDate : today);
        return new OrderFacts(value, delivered, estimatedDate, delayDays, earlierComplaints);
    }
}
