package com.complainttriage.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.complainttriage.ai.Language;

class ReplyTemplatesTest {

    static final ReplyTemplates TEMPLATES = new ReplyTemplates();
    static final LocalDate ESTIMATED = LocalDate.of(2018, 4, 3);

    @Test
    void polishReplyHasThePolishDate() {
        assertThat(TEMPLATES.automaticReply(Language.PL, ESTIMATED))
                .startsWith("Dzień dobry")
                .contains("03.04.2018");
    }

    @Test
    void portugueseReplyHasTheBrazilianDate() {
        assertThat(TEMPLATES.automaticReply(Language.PT, ESTIMATED))
                .startsWith("Olá")
                .contains("03/04/2018");
    }

    @Test
    void englishReplyHasTheEnglishDate() {
        assertThat(TEMPLATES.automaticReply(Language.EN, ESTIMATED))
                .startsWith("Hello")
                .contains("3 April 2018");
    }

    @Test
    void unknownLanguageGetsTheEnglishReply() {
        assertThat(TEMPLATES.automaticReply(null, ESTIMATED))
                .isEqualTo(TEMPLATES.automaticReply(Language.EN, ESTIMATED));
    }

    @ParameterizedTest
    @EnumSource(Language.class)
    void repliesPromiseNothingButTheEstimatedDate(Language language) {
        assertThat(TEMPLATES.automaticReply(language, ESTIMATED).toLowerCase())
                .doesNotContain("refund", "compensation", "zwrot", "rekompensat", "reembolso", "indeniza");
    }
}
