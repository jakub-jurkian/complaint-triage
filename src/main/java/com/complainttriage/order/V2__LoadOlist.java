package com.complainttriage.order;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.InputStreamReader;
import java.io.Reader;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.postgresql.PGConnection;
import org.postgresql.copy.CopyManager;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Creates the read-only Olist tables and loads the CSV subset from {@code src/main/resources/olist/}.
 * Columns match the CSV files one to one; foreign keys reject a subset without referential integrity.
 */
@Component
public class V2__LoadOlist extends BaseJavaMigration {

    private static final String SCHEMA = """
            create table olist_customers (
                customer_id              varchar(32) primary key,
                customer_unique_id       varchar(32) not null,
                customer_zip_code_prefix varchar(5),
                customer_city            text,
                customer_state           varchar(2)
            );
            create index olist_customers_unique_id_idx on olist_customers (customer_unique_id);

            create table olist_orders (
                order_id                      varchar(32) primary key,
                customer_id                   varchar(32) not null references olist_customers,
                order_status                  varchar(16) not null,
                order_purchase_timestamp      timestamp   not null,
                order_approved_at             timestamp,
                order_delivered_carrier_date  timestamp,
                order_delivered_customer_date timestamp,
                order_estimated_delivery_date timestamp   not null
            );
            create index olist_orders_customer_id_idx on olist_orders (customer_id);

            create table olist_order_items (
                order_id            varchar(32) not null references olist_orders,
                order_item_id       integer     not null,
                product_id          varchar(32) not null,
                seller_id           varchar(32) not null,
                shipping_limit_date timestamp   not null,
                price               numeric(10, 2) not null,
                freight_value       numeric(10, 2) not null,
                primary key (order_id, order_item_id)
            );

            create table olist_order_payments (
                order_id             varchar(32) not null references olist_orders,
                payment_sequential   integer     not null,
                payment_type         varchar(16) not null,
                payment_installments integer     not null,
                payment_value        numeric(10, 2) not null,
                primary key (order_id, payment_sequential)
            );

            -- review_id is not unique in Olist, so this table has no primary key
            create table olist_order_reviews (
                review_id               varchar(32) not null,
                order_id                varchar(32) not null references olist_orders,
                review_score            smallint    not null,
                review_comment_title    text,
                review_comment_message  text,
                review_creation_date    timestamp   not null,
                review_answer_timestamp timestamp   not null
            );
            create index olist_order_reviews_order_id_idx on olist_order_reviews (order_id);
            """;

    /** Loaded in this order, so that every foreign key points to rows that already exist. */
    private static final List<String> TABLES =
            List.of("customers", "orders", "order_items", "order_payments", "order_reviews");

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        try (Statement statement = connection.createStatement()) {
            statement.execute(SCHEMA);
        }
        CopyManager copy = connection.unwrap(PGConnection.class).getCopyAPI();
        for (String table : TABLES) {
            var csv = new ClassPathResource("olist/olist_" + table + "_dataset.csv");
            try (Reader reader = new InputStreamReader(csv.getInputStream(), UTF_8)) {
                copy.copyIn("COPY olist_" + table + " FROM STDIN WITH (FORMAT csv, HEADER true)", reader);
            }
        }
    }
}
