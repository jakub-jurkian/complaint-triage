package com.complainttriage.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.retry.TransientAiException;

class TriageValidatorTest {

    static final String VALID = """
            {"category": "DELIVERY", "urgency": "HIGH", "legalThreat": false, "language": "PL",
             "summary": "The order has not arrived after a week."}
            """;

    static final String UNKNOWN_CATEGORY = """
            {"category": "LOST", "urgency": "HIGH", "legalThreat": false, "language": "PL", "summary": "Lost."}
            """;

    static final String MISSING_LEGAL_THREAT = """
            {"category": "DELIVERY", "urgency": "HIGH", "language": "PL", "summary": "Late."}
            """;

    static final String MESSAGE = "Minął tydzień i nic!!!";

    static TriageValidator validator(ChatModel model) {
        return new TriageValidator(new TriageClassifier(ChatClient.builder(model)));
    }

    @Test
    void validOutputIsReturned() {
        var model = new StubChatModel(VALID);

        var result = validator(model).classify(MESSAGE);

        assertThat(result).contains(new TriageResult(
                Category.DELIVERY, Urgency.HIGH, false, Language.PL, "The order has not arrived after a week."));
        assertThat(model.prompts()).hasSize(1);
    }

    @Test
    void malformedThenValidOutputIsRetried() {
        var model = new StubChatModel(StubChatModel.INVALID_OUTPUT, UNKNOWN_CATEGORY, VALID);

        var result = validator(model).classify(MESSAGE);

        assertThat(result).hasValueSatisfying(r -> assertThat(r.category()).isEqualTo(Category.DELIVERY));
        assertThat(model.prompts()).hasSize(3);
    }

    @Test
    void missingFieldCountsAsMalformed() {
        var model = new StubChatModel(MISSING_LEGAL_THREAT, VALID);

        assertThat(validator(model).classify(MESSAGE)).isPresent();
        assertThat(model.prompts()).hasSize(2);
    }

    @Test
    void alwaysMalformedOutputLeadsToFallbackAfterThreeAttempts() {
        var model = new StubChatModel(StubChatModel.INVALID_OUTPUT);

        assertThat(validator(model).classify(MESSAGE)).isEmpty();
        assertThat(model.prompts()).hasSize(TriageValidator.MAX_ATTEMPTS);
    }

    @Test
    void unreachableModelLeadsToFallbackWithoutValidationRetries() {
        var calls = new int[1];
        ChatModel unreachable = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                calls[0]++;
                throw new TransientAiException("503 - model unavailable");
            }
        };

        assertThat(validator(unreachable).classify(MESSAGE)).isEmpty();
        assertThat(calls[0]).isEqualTo(1);
    }
}
