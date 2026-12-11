package com.complainttriage.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Classification against the live Ollama model; excluded by default and in CI (see the README). */
@Tag("llm")
@SpringBootTest
@Testcontainers
class TriageClassifierLlmIT {

    /** A real Olist review with score 1: "I did not receive the product, and no contact from the seller either". */
    static final String REVIEW_ID = "c54629f4fc4dcf65a10efb35322ec769";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TriageValidator validator;

    @Test
    void lowScoreOlistReviewIsClassifiedIntoAValidCategory() {
        String review = jdbc.sql("""
                        select review_comment_message from olist_order_reviews
                         where review_id = ? and review_score <= 2
                        """)
                .param(REVIEW_ID)
                .query(String.class)
                .single();

        var result = validator.classify(review);

        assertThat(result).hasValueSatisfying(r -> {
            assertThat(r.category()).isEqualTo(Category.DELIVERY);
            assertThat(r.language()).isEqualTo(Language.PT);
            assertThat(r.legalThreat()).isFalse();
        });
    }
}
