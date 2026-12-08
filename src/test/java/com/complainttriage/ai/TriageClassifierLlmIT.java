package com.complainttriage.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Classification against the live Ollama model; excluded by default and in CI (see the README). */
@Tag("llm")
@SpringBootTest
@Testcontainers
class TriageClassifierLlmIT {

    // Sample low-score review in the style of Olist; replaced by a real review from the dataset in stage 2
    static final String REVIEW = "Comprei o produto e até agora não recebi, o prazo de entrega já passou faz uma semana.";

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    TriageValidator validator;

    @Test
    void portugueseReviewIsClassifiedIntoAValidCategory() {
        var result = validator.classify(REVIEW);

        assertThat(result).hasValueSatisfying(r -> {
            assertThat(r.category()).isEqualTo(Category.DELIVERY);
            assertThat(r.language()).isEqualTo(Language.PT);
            assertThat(r.legalThreat()).isFalse();
        });
    }
}
