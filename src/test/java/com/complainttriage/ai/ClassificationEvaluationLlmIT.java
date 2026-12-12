package com.complainttriage.ai;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Classification accuracy on the hand-labelled Olist reviews in {@code evaluation/labels.csv}, against the
 * live model; excluded by default and in CI. It writes {@code target/evaluation/results.csv} and logs a summary
 * for docs/evaluation/RESULTS.md. It asserts no accuracy threshold, because the model output varies.
 */
@Tag("llm")
@SpringBootTest
@Testcontainers
class ClassificationEvaluationLlmIT {

    private static final Logger log = LoggerFactory.getLogger(ClassificationEvaluationLlmIT.class);

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TriageValidator validator;

    record Label(String reviewId, Category category, boolean legalThreat, Category alsoOk) {
    }

    /** {@code result} is {@code null} after a fallback. */
    record Outcome(Label label, TriageResult result, long millis) {

        String predicted() {
            return result == null ? "FALLBACK" : result.category().name();
        }

        boolean strict() {
            return result != null && result.category() == label.category();
        }

        boolean lenient() {
            return strict() || (result != null && result.category() == label.alsoOk());
        }
    }

    @Test
    void classifiesTheLabelledReviews() throws IOException {
        List<Outcome> outcomes = new ArrayList<>();
        for (Label label : labels()) {
            // review_id is not unique in Olist: one review can belong to several orders, with the same text
            String review = jdbc.sql("""
                            select distinct review_comment_message from olist_order_reviews
                             where review_id = ? and review_score <= 2
                            """)
                    .param(label.reviewId())
                    .query(String.class)
                    .single();
            long start = System.nanoTime();
            TriageResult result = validator.classify(review).orElse(null);
            outcomes.add(new Outcome(label, result, (System.nanoTime() - start) / 1_000_000));
        }

        writeResults(outcomes);
        log.info("Evaluation summary\n{}", summary(outcomes));
        assertThat(outcomes).hasSize(40);
    }

    private static List<Label> labels() throws IOException {
        String csv = new ClassPathResource("evaluation/labels.csv").getContentAsString(UTF_8);
        return csv.lines()
                .filter(line -> !line.startsWith("#") && !line.startsWith("review_id") && !line.isBlank())
                .map(line -> line.split(",", 5))
                .map(f -> new Label(f[0], Category.valueOf(f[1]), Boolean.parseBoolean(f[2]),
                        f[3].isEmpty() ? null : Category.valueOf(f[3])))
                .toList();
    }

    private static void writeResults(List<Outcome> outcomes) throws IOException {
        var lines = new ArrayList<String>();
        lines.add("review_id,label,also_ok,predicted,strict,lenient,legal_label,legal_predicted,language,millis");
        for (Outcome o : outcomes) {
            lines.add(String.join(",", o.label().reviewId(), o.label().category().name(),
                    o.label().alsoOk() == null ? "" : o.label().alsoOk().name(), o.predicted(),
                    String.valueOf(o.strict()), String.valueOf(o.lenient()), String.valueOf(o.label().legalThreat()),
                    o.result() == null ? "" : String.valueOf(o.result().legalThreat()),
                    o.result() == null ? "" : o.result().language().name(), String.valueOf(o.millis())));
        }
        Path file = Path.of("target", "evaluation", "results.csv");
        Files.createDirectories(file.getParent());
        Files.write(file, lines, UTF_8);
    }

    private static String summary(List<Outcome> outcomes) {
        int n = outcomes.size();
        long strict = outcomes.stream().filter(Outcome::strict).count();
        long lenient = outcomes.stream().filter(Outcome::lenient).count();
        long fallbacks = outcomes.stream().filter(o -> o.result() == null).count();
        long portuguese = outcomes.stream().filter(o -> o.result() != null && o.result().language() == Language.PT).count();
        long truePositive = outcomes.stream()
                .filter(o -> o.label().legalThreat() && o.result() != null && o.result().legalThreat()).count();
        long falsePositive = outcomes.stream()
                .filter(o -> !o.label().legalThreat() && o.result() != null && o.result().legalThreat()).count();
        long labelledThreats = outcomes.stream().filter(o -> o.label().legalThreat()).count();
        double meanSeconds = outcomes.stream().mapToLong(Outcome::millis).average().orElse(0) / 1000;
        double maxSeconds = outcomes.stream().mapToLong(Outcome::millis).max().orElse(0) / 1000.0;

        Map<String, Map<String, Integer>> confusion = new TreeMap<>();
        for (Outcome o : outcomes) {
            confusion.computeIfAbsent(o.label().category().name(), k -> new TreeMap<>()).merge(o.predicted(), 1, Integer::sum);
        }

        return String.format(Locale.ROOT, """
                category accuracy: strict %d/%d, lenient %d/%d
                legal threat: %d of %d found, %d false alarms
                language PT: %d/%d, fallbacks: %d
                time: mean %.1f s, slowest %.1f s
                confusion (label -> predicted): %s""", strict, n, lenient, n, truePositive, labelledThreats,
                falsePositive, portuguese, n, fallbacks, meanSeconds, maxSeconds, confusion);
    }
}
