package com.complainttriage.ai;

import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import tools.jackson.core.JacksonException;

/**
 * Steps 3 and 4: asks {@link TriageClassifier} and validates the result.
 * Malformed output is retried at most twice; a model that cannot be reached is not retried here,
 * because Spring AI has already retried the call.
 */
@Component
public class TriageValidator {

    static final int MAX_ATTEMPTS = 3;

    private static final Logger log = LoggerFactory.getLogger(TriageValidator.class);

    private final TriageClassifier classifier;

    public TriageValidator(TriageClassifier classifier) {
        this.classifier = classifier;
    }

    /** @return a valid classification, or empty when the caller must use {@link TriageResult#FALLBACK} */
    public Optional<TriageResult> classify(String message) {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            TriageResult result;
            try {
                result = classifier.classify(message);
            } catch (JacksonException e) {
                log.warn("Malformed model output, attempt {} of {}: {}", attempt, MAX_ATTEMPTS, e.getOriginalMessage());
                continue;
            } catch (RuntimeException e) {
                log.warn("Model unavailable, using the fallback classification", e);
                return Optional.empty();
            }
            if (isValid(result)) {
                return Optional.of(result);
            }
            log.warn("Incomplete model output, attempt {} of {}: {}", attempt, MAX_ATTEMPTS, result);
        }
        log.warn("No valid model output after {} attempts, using the fallback classification", MAX_ATTEMPTS);
        return Optional.empty();
    }

    static boolean isValid(@Nullable TriageResult result) {
        return result != null
                && result.category() != null
                && result.urgency() != null
                && result.legalThreat() != null
                && result.language() != null
                && StringUtils.hasText(result.summary());
    }
}
