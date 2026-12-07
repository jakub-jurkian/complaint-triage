package com.complainttriage.ai;

/**
 * Classification of a complaint returned by the model.
 * {@code legalThreat} is a {@link Boolean} so that a missing value in the model output can be detected.
 */
public record TriageResult(
        Category category,
        Urgency urgency,
        Boolean legalThreat,
        Language language,
        String summary) {

    /** Fixed classification used when the model fails; the decision rules still run on the order facts. */
    public static final TriageResult FALLBACK =
            new TriageResult(Category.OTHER, Urgency.NORMAL, false, Language.EN, null);
}
