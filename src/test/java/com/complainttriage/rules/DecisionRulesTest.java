package com.complainttriage.rules;

import static com.complainttriage.ai.Category.DAMAGED;
import static com.complainttriage.ai.Category.DELIVERY;
import static com.complainttriage.ai.Category.OTHER;
import static com.complainttriage.ai.Category.REFUND;
import static com.complainttriage.ai.Urgency.HIGH;
import static com.complainttriage.ai.Urgency.LOW;
import static com.complainttriage.ai.Urgency.NORMAL;
import static com.complainttriage.rules.Route.AGENT;
import static com.complainttriage.rules.Route.AUTOMATIC_REPLY;
import static com.complainttriage.rules.Route.SENIOR_AGENT;
import static com.complainttriage.rules.Route.TEAM_LEAD;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.complainttriage.TriageProperties;
import com.complainttriage.ai.Category;
import com.complainttriage.ai.Language;
import com.complainttriage.ai.TriageResult;
import com.complainttriage.ai.Urgency;
import com.complainttriage.order.OrderFacts;

class DecisionRulesTest {

    static final TriageProperties PROPERTIES = new TriageProperties(
            LocalDate.of(2018, 4, 1), new BigDecimal("1000"), 7,
            new TriageProperties.Alert("", Duration.ofSeconds(3)));

    static final DecisionRules RULES = new DecisionRules(PROPERTIES);

    static final BigDecimal ORDINARY = new BigDecimal("150.00");
    static final LocalDate ESTIMATED = LocalDate.of(2018, 4, 3);

    static TriageResult triage(Category category, Urgency urgency) {
        return new TriageResult(category, urgency, false, Language.EN, "Summary.");
    }

    static TriageResult legalThreat(Category category) {
        return new TriageResult(category, NORMAL, true, Language.EN, "Summary.");
    }

    /** An order in transit, not late (2 days left), worth 150 BRL, from a customer without earlier complaints. */
    static OrderFacts inTransit() {
        return new OrderFacts(ORDINARY, false, ESTIMATED, -2, 0);
    }

    static OrderFacts facts(BigDecimal value, boolean delivered, int delayDays, int earlierComplaints) {
        return new OrderFacts(value, delivered, ESTIMATED, delayDays, earlierComplaints);
    }

    /** The example decisions of docs/PROJECT.md, section 3. */
    @Nested
    class ExampleDecisions {

        @Test
        void whereIsMyParcelInTransitBeforeTheEstimatedDateGetsAnAutomaticReply() {
            var decision = RULES.decide(triage(DELIVERY, NORMAL), facts(ORDINARY, false, -2, 0));

            assertThat(decision.route()).isEqualTo(AUTOMATIC_REPLY);
            assertThat(decision.priority()).isEqualTo(NORMAL);
        }

        @Test
        void whereIsMyParcelDeliveredThreeDaysAgoGoesToAnAgent() {
            var decision = RULES.decide(triage(DELIVERY, NORMAL), facts(ORDINARY, true, -1, 0));

            assertThat(decision.route()).isEqualTo(AGENT);
            assertThat(decision.priority()).isEqualTo(NORMAL);
            assertThat(decision.justification()).contains("delivered");
        }

        @Test
        void aWeekHasPassedNineDaysLateGoesToAnAgentWithHighPriority() {
            var decision = RULES.decide(triage(DELIVERY, HIGH), facts(ORDINARY, false, 9, 0));

            assertThat(decision.route()).isEqualTo(AGENT);
            assertThat(decision.priority()).isEqualTo(HIGH);
        }

        @Test
        void damagedOrderAboveTheThresholdGoesToASeniorAgent() {
            var decision = RULES.decide(triage(DAMAGED, NORMAL), facts(new BigDecimal("2400.00"), true, -5, 0));

            assertThat(decision.route()).isEqualTo(SENIOR_AGENT);
            assertThat(decision.priority()).isEqualTo(NORMAL);
            assertThat(decision.justification()).contains("2400.00 BRL", "1000 BRL");
        }

        @Test
        void legalThreatAfterTwoEarlierComplaintsGoesToTheTeamLeadWithHighPriority() {
            var decision = RULES.decide(legalThreat(OTHER), facts(ORDINARY, true, -5, 2));

            assertThat(decision.route()).isEqualTo(TEAM_LEAD);
            assertThat(decision.priority()).isEqualTo(HIGH);
        }

        @Test
        void fallbackWithTwoEarlierComplaintsGoesToTheTeamLead() {
            var decision = RULES.decide(TriageResult.FALLBACK, facts(ORDINARY, false, -2, 2));

            assertThat(decision.route()).isEqualTo(TEAM_LEAD);
            assertThat(decision.priority()).isEqualTo(HIGH);
        }

        @Test
        void fallbackForAnOrdinaryOrderGoesToAnAgent() {
            var decision = RULES.decide(TriageResult.FALLBACK, inTransit());

            assertThat(decision.route()).isEqualTo(AGENT);
            assertThat(decision.priority()).isEqualTo(NORMAL);
        }
    }

    @Nested
    class RuleOrder {

        @Test
        void legalThreatOnAHighValueOrderGoesToTheTeamLead() {
            var decision = RULES.decide(legalThreat(DAMAGED), facts(new BigDecimal("2400.00"), true, -5, 0));

            assertThat(decision.route()).isEqualTo(TEAM_LEAD);
            assertThat(decision.justification()).contains("legal threat");
        }

        @Test
        void twoEarlierComplaintsOnAHighValueOrderGoTheTeamLead() {
            var decision = RULES.decide(triage(REFUND, LOW), facts(new BigDecimal("2400.00"), true, -5, 2));

            assertThat(decision.route()).isEqualTo(TEAM_LEAD);
            assertThat(decision.justification()).contains("2 earlier complaints");
        }

        @Test
        void deliveryQuestionOnAHighValueOrderGoesToASeniorAgentNotToTheAutomaticReply() {
            var decision = RULES.decide(triage(DELIVERY, NORMAL), facts(new BigDecimal("2400.00"), false, -2, 0));

            assertThat(decision.route()).isEqualTo(SENIOR_AGENT);
        }
    }

    /** Rule 3 needs all five conditions; each one alone blocks the automatic reply. */
    @Nested
    class AutomaticReply {

        @Test
        void otherCategoryGoesToAnAgent() {
            assertThat(RULES.decide(triage(DAMAGED, NORMAL), inTransit()).route()).isEqualTo(AGENT);
        }

        @Test
        void deliveredOrderGoesToAnAgent() {
            assertThat(RULES.decide(triage(DELIVERY, NORMAL), facts(ORDINARY, true, -2, 0)).route()).isEqualTo(AGENT);
        }

        @Test
        void oneDayLateGoesToAnAgent() {
            var decision = RULES.decide(triage(DELIVERY, NORMAL), facts(ORDINARY, false, 1, 0));

            assertThat(decision.route()).isEqualTo(AGENT);
            assertThat(decision.justification()).contains("1 day late");
        }

        @Test
        void highUrgencyGoesToAnAgent() {
            assertThat(RULES.decide(triage(DELIVERY, HIGH), inTransit()).route()).isEqualTo(AGENT);
        }

        @Test
        void oneEarlierComplaintGoesToAnAgent() {
            var decision = RULES.decide(triage(DELIVERY, NORMAL), facts(ORDINARY, false, -2, 1));

            assertThat(decision.route()).isEqualTo(AGENT);
            assertThat(decision.justification()).contains("1 earlier complaint");
        }

        @Test
        void dueTodayIsNotLateYet() {
            assertThat(RULES.decide(triage(DELIVERY, LOW), facts(ORDINARY, false, 0, 0)).route())
                    .isEqualTo(AUTOMATIC_REPLY);
        }
    }

    @Nested
    class Boundaries {

        @Test
        void oneEarlierComplaintIsNotEnoughForTheTeamLead() {
            assertThat(RULES.decide(triage(OTHER, NORMAL), facts(ORDINARY, true, -5, 1)).route()).isEqualTo(AGENT);
        }

        @Test
        void valueEqualToTheThresholdIsNotHighValue() {
            assertThat(RULES.decide(triage(DAMAGED, NORMAL), facts(new BigDecimal("1000.00"), true, -5, 0)).route())
                    .isEqualTo(AGENT);
        }

        @Test
        void valueJustAboveTheThresholdIsHighValue() {
            assertThat(RULES.decide(triage(DAMAGED, NORMAL), facts(new BigDecimal("1000.01"), true, -5, 0)).route())
                    .isEqualTo(SENIOR_AGENT);
        }

        @Test
        void sevenDaysLateKeepsTheUrgencyAsPriority() {
            assertThat(RULES.decide(triage(DELIVERY, NORMAL), facts(ORDINARY, false, 7, 0)).priority())
                    .isEqualTo(NORMAL);
        }

        @Test
        void moreThanSevenDaysLateRaisesThePriority() {
            var decision = RULES.decide(triage(DELIVERY, LOW), facts(ORDINARY, false, 8, 0));

            assertThat(decision.priority()).isEqualTo(HIGH);
            assertThat(decision.justification())
                    .isEqualTo("Agent: the delivery is 8 days late. Priority HIGH: late by more than 7 days.");
        }

        @Test
        void lowUrgencyStaysLow() {
            assertThat(RULES.decide(triage(OTHER, LOW), facts(ORDINARY, true, -5, 0)).priority()).isEqualTo(LOW);
        }

        @Test
        void highValueRouteKeepsAHighUrgency() {
            assertThat(RULES.decide(triage(DAMAGED, HIGH), facts(new BigDecimal("2400.00"), true, -5, 0)).priority())
                    .isEqualTo(HIGH);
        }
    }
}
