package com.complainttriage.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class OrderFactsQueryTest {

    static final LocalDate TODAY = LocalDate.of(2018, 4, 1);
    static final LocalDate ESTIMATED = LocalDate.of(2018, 3, 30);

    @Test
    void deliveredTodayCountsAsDelivered() {
        var facts = OrderFactsQuery.facts(BigDecimal.TEN, TODAY, ESTIMATED, 0, TODAY);

        assertThat(facts.delivered()).isTrue();
        assertThat(facts.delayDays()).isEqualTo(2);
    }

    @Test
    void deliveredTomorrowIsStillInTransitAndLateFromTheEstimate() {
        var facts = OrderFactsQuery.facts(BigDecimal.TEN, TODAY.plusDays(1), ESTIMATED, 0, TODAY);

        assertThat(facts.delivered()).isFalse();
        assertThat(facts.delayDays()).isEqualTo(2);
    }

    @Test
    void withoutADeliveryDateTheDelayRunsUntilToday() {
        var facts = OrderFactsQuery.facts(BigDecimal.TEN, null, TODAY.plusDays(5), 3, TODAY);

        assertThat(facts.delivered()).isFalse();
        assertThat(facts.delayDays()).isEqualTo(-5);
        assertThat(facts.earlierComplaints()).isEqualTo(3);
    }
}
