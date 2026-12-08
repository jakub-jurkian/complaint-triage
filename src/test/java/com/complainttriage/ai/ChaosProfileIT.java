package com.complainttriage.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@ActiveProfiles("chaos")
@Testcontainers
class ChaosProfileIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    ApplicationContext context;

    @Autowired
    TriageValidator validator;

    @Test
    void stubReplacesTheModelAndClassificationFallsBack() {
        assertThat(context.getBeansOfType(ChatModel.class).values())
                .singleElement()
                .isInstanceOf(StubChatModel.class);

        assertThat(validator.classify("Where is my parcel?")).isEmpty();
    }
}
