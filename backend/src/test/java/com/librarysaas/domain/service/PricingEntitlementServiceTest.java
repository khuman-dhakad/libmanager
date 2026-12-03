package com.librarysaas.domain.service;

import com.librarysaas.domain.enums.BillingCycle;
import com.librarysaas.domain.enums.FeatureKey;
import com.librarysaas.domain.enums.PlanTier;
import com.librarysaas.domain.enums.SeatBracket;
import com.librarysaas.domain.enums.SubscriptionStatus;
import com.librarysaas.domain.service.PricingEntitlementService.DenialReason;
import com.librarysaas.domain.service.PricingEntitlementService.EntitlementContext;
import com.librarysaas.domain.service.PricingEntitlementService.EntitlementDecision;
import com.librarysaas.domain.service.PricingEntitlementService.PricingQuote;
import com.librarysaas.domain.service.PricingEntitlementService.SeatBracketTransition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PricingEntitlementServiceTest {

    private final PricingEntitlementService service = new PricingEntitlementService();
    private static final Instant NOW = Instant.parse("2026-11-26T09:00:00Z");

    static Stream<Arguments> all24SeatBracketTierCycleCombinations() {
        return Stream.of(
                // 1–50 Seats (sample seat count = 40)
                Arguments.of(40, SeatBracket.SEATS_1_50, PlanTier.BASIC, BillingCycle.MONTHLY, "59.00", "59.00", 0, 0),
                Arguments.of(40, SeatBracket.SEATS_1_50, PlanTier.BASIC, BillingCycle.YEARLY, "590.00", "59.00", 0, 0),
                Arguments.of(40, SeatBracket.SEATS_1_50, PlanTier.MINI, BillingCycle.MONTHLY, "159.00", "159.00", 200, 2),
                Arguments.of(40, SeatBracket.SEATS_1_50, PlanTier.MINI, BillingCycle.YEARLY, "1590.00", "159.00", 200, 2),
                Arguments.of(40, SeatBracket.SEATS_1_50, PlanTier.PRO, BillingCycle.MONTHLY, "349.00", "349.00", 300, 3),
                Arguments.of(40, SeatBracket.SEATS_1_50, PlanTier.PRO, BillingCycle.YEARLY, "3490.00", "349.00", 300, 3),

                // 51–100 Seats (sample seat count = 80)
                Arguments.of(80, SeatBracket.SEATS_51_100, PlanTier.BASIC, BillingCycle.MONTHLY, "99.00", "99.00", 0, 0),
                Arguments.of(80, SeatBracket.SEATS_51_100, PlanTier.BASIC, BillingCycle.YEARLY, "990.00", "99.00", 0, 0),
                Arguments.of(80, SeatBracket.SEATS_51_100, PlanTier.MINI, BillingCycle.MONTHLY, "199.00", "199.00", 400, 2),
                Arguments.of(80, SeatBracket.SEATS_51_100, PlanTier.MINI, BillingCycle.YEARLY, "1990.00", "199.00", 400, 2),
                Arguments.of(80, SeatBracket.SEATS_51_100, PlanTier.PRO, BillingCycle.MONTHLY, "399.00", "399.00", 600, 3),
                Arguments.of(80, SeatBracket.SEATS_51_100, PlanTier.PRO, BillingCycle.YEARLY, "3990.00", "399.00", 600, 3),

                // 101–200 Seats (sample seat count = 150)
                Arguments.of(150, SeatBracket.SEATS_101_200, PlanTier.BASIC, BillingCycle.MONTHLY, "149.00", "149.00", 0, 0),
                Arguments.of(150, SeatBracket.SEATS_101_200, PlanTier.BASIC, BillingCycle.YEARLY, "1490.00", "149.00", 0, 0),
                Arguments.of(150, SeatBracket.SEATS_101_200, PlanTier.MINI, BillingCycle.MONTHLY, "269.00", "269.00", 800, 2),
                Arguments.of(150, SeatBracket.SEATS_101_200, PlanTier.MINI, BillingCycle.YEARLY, "2690.00", "269.00", 800, 2),
                Arguments.of(150, SeatBracket.SEATS_101_200, PlanTier.PRO, BillingCycle.MONTHLY, "499.00", "499.00", 1200, 3),
                Arguments.of(150, SeatBracket.SEATS_101_200, PlanTier.PRO, BillingCycle.YEARLY, "4990.00", "499.00", 1200, 3),

                // 201+ Seats (sample seat count = 250)
                Arguments.of(250, SeatBracket.SEATS_201_PLUS, PlanTier.BASIC, BillingCycle.MONTHLY, "199.00", "199.00", 0, 0),
                Arguments.of(250, SeatBracket.SEATS_201_PLUS, PlanTier.BASIC, BillingCycle.YEARLY, "1990.00", "199.00", 0, 0),
                Arguments.of(250, SeatBracket.SEATS_201_PLUS, PlanTier.MINI, BillingCycle.MONTHLY, "349.00", "349.00", 1200, 2),
                Arguments.of(250, SeatBracket.SEATS_201_PLUS, PlanTier.MINI, BillingCycle.YEARLY, "3490.00", "349.00", 1200, 2),
                Arguments.of(250, SeatBracket.SEATS_201_PLUS, PlanTier.PRO, BillingCycle.MONTHLY, "599.00", "599.00", 1800, 3),
                Arguments.of(250, SeatBracket.SEATS_201_PLUS, PlanTier.PRO, BillingCycle.YEARLY, "5990.00", "599.00", 1800, 3)
        );
    }

    @ParameterizedTest(name = "Seats={0} ({1}), Tier={2}, Cycle={3} => ₹{4}, WA={6}")
    @MethodSource("all24SeatBracketTierCycleCombinations")
    void shouldCalculateExactPricingAndQuotasAcrossAll24Combinations(
            int seats,
            SeatBracket expectedBracket,
            PlanTier tier,
            BillingCycle cycle,
            String expectedAmountInr,
            String expectedMonthlyEqInr,
            int expectedWaQuota,
            int expectedPerStudentCap
    ) {
        PricingQuote quote = service.calculatePricingQuote(tier, cycle, seats);

        assertThat(quote.seatBracket()).isEqualTo(expectedBracket);
        assertThat(quote.planTier()).isEqualTo(tier);
        assertThat(quote.billingCycle()).isEqualTo(cycle);
        assertThat(quote.amountInr()).isEqualByComparingTo(expectedAmountInr);
        assertThat(quote.monthlyEquivalentInr()).isEqualByComparingTo(expectedMonthlyEqInr);
        assertThat(quote.waMonthlyQuota()).isEqualTo(expectedWaQuota);
        assertThat(quote.perStudentMonthlyWaCap()).isEqualTo(expectedPerStudentCap);
    }

    @Test
    @DisplayName("Seat bracket boundary values resolve cleanly and reject negative counts")
    void shouldResolveSeatBracketBoundaries() {
        assertThat(service.resolveSeatBracket(0)).isEqualTo(SeatBracket.SEATS_1_50);
        assertThat(service.resolveSeatBracket(50)).isEqualTo(SeatBracket.SEATS_1_50);
        assertThat(service.resolveSeatBracket(51)).isEqualTo(SeatBracket.SEATS_51_100);
        assertThat(service.resolveSeatBracket(100)).isEqualTo(SeatBracket.SEATS_51_100);
        assertThat(service.resolveSeatBracket(101)).isEqualTo(SeatBracket.SEATS_101_200);
        assertThat(service.resolveSeatBracket(200)).isEqualTo(SeatBracket.SEATS_101_200);
        assertThat(service.resolveSeatBracket(201)).isEqualTo(SeatBracket.SEATS_201_PLUS);
        assertThatThrownBy(() -> service.resolveSeatBracket(-1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("30-day Pro trial grants full Pro access through Day 30 and locks paid features on Day 31")
    void shouldEnforce30DayProTrialAndDay31Downgrade() {
        Instant signup = Instant.parse("2026-11-01T00:00:00Z");
        Instant day30Boundary = signup.plus(30, ChronoUnit.DAYS);
        Instant day31 = day30Boundary.plusSeconds(1);

        EntitlementContext trialCtx = new EntitlementContext(
                PlanTier.TRIAL,
                SeatBracket.SEATS_1_50,
                SubscriptionStatus.TRIALING,
                signup,
                day30Boundary,
                null,
                300,
                10,
                1,
                1
        );

        for (FeatureKey feature : FeatureKey.values()) {
            EntitlementDecision onDay30 = service.checkFeatureEntitlement(trialCtx, feature, 0, day30Boundary);
            assertThat(onDay30.allowed()).as("Day 30 feature %s", feature).isTrue();
            assertThat(onDay30.effectiveTier()).isEqualTo(PlanTier.PRO);
            assertThat(onDay30.trialActive()).isTrue();
        }

        for (FeatureKey feature : FeatureKey.values()) {
            EntitlementDecision onDay31 = service.checkFeatureEntitlement(trialCtx, feature, 0, day31);
            assertThat(onDay31.allowed()).as("Day 31 feature %s", feature).isFalse();
            assertThat(onDay31.effectiveTier()).isEqualTo(PlanTier.BASIC);
            assertThat(onDay31.trialExpired()).isTrue();
            assertThat(onDay31.reason()).isEqualTo(DenialReason.TRIAL_EXPIRED);
        }
    }

    @Test
    @DisplayName("Basic plan blocks variable-cost features and limits org to 1 branch and 1 admin")
    void shouldGateBasicPlanFeatures() {
        EntitlementContext basicCtx = new EntitlementContext(
                PlanTier.BASIC,
                SeatBracket.SEATS_1_50,
                SubscriptionStatus.ACTIVE,
                NOW.minus(10, ChronoUnit.DAYS),
                null,
                NOW.plus(20, ChronoUnit.DAYS),
                0,
                0,
                1,
                1
        );

        for (FeatureKey feature : FeatureKey.values()) {
            EntitlementDecision decision = service.checkFeatureEntitlement(basicCtx, feature, NOW);
            assertThat(decision.allowed()).isFalse();
        }

        assertThat(service.canAddBranch(basicCtx, NOW)).isFalse();
        assertThat(service.canAddStaffMember(basicCtx, NOW)).isFalse();

        EntitlementContext emptyBasicCtx = new EntitlementContext(
                PlanTier.BASIC,
                SeatBracket.SEATS_1_50,
                SubscriptionStatus.ACTIVE,
                NOW,
                null,
                NOW.plus(20, ChronoUnit.DAYS),
                0,
                0,
                0,
                0
        );
        assertThat(service.canAddBranch(emptyBasicCtx, NOW)).isTrue();
        assertThat(service.canAddStaffMember(emptyBasicCtx, NOW)).isTrue();
    }

    @Test
    @DisplayName("Mini plan enables WA Receipts/Due, KYC uploads & full reports while holding back Expiry & Multi-Branch")
    void shouldGateMiniVsProPlanFeatures() {
        EntitlementContext miniCtx = new EntitlementContext(
                PlanTier.MINI,
                SeatBracket.SEATS_51_100,
                SubscriptionStatus.ACTIVE,
                NOW.minus(5, ChronoUnit.DAYS),
                null,
                NOW.plus(25, ChronoUnit.DAYS),
                400,
                150,
                1,
                1
        );

        assertThat(service.checkFeatureEntitlement(miniCtx, FeatureKey.WHATSAPP_RECEIPT, NOW).allowed()).isTrue();
        assertThat(service.checkFeatureEntitlement(miniCtx, FeatureKey.WHATSAPP_DUE, NOW).allowed()).isTrue();
        assertThat(service.checkFeatureEntitlement(miniCtx, FeatureKey.FINANCIAL_REPORTS, NOW).allowed()).isTrue();
        assertThat(service.checkFeatureEntitlement(miniCtx, FeatureKey.EXPENSE_TRACKER, NOW).allowed()).isTrue();
        assertThat(service.checkFeatureEntitlement(miniCtx, FeatureKey.CUSTOM_KYC_FIELDS, NOW).allowed()).isTrue();

        assertThat(service.checkFeatureEntitlement(miniCtx, FeatureKey.WHATSAPP_EXPIRY, NOW).reason())
                .isEqualTo(DenialReason.PLAN_UPGRADE_REQUIRED);
        assertThat(service.checkFeatureEntitlement(miniCtx, FeatureKey.MULTI_BRANCH, NOW).reason())
                .isEqualTo(DenialReason.BRANCH_LIMIT_REACHED);
        assertThat(service.checkFeatureEntitlement(miniCtx, FeatureKey.MULTI_STAFF, NOW).reason())
                .isEqualTo(DenialReason.STAFF_LIMIT_REACHED);
    }

    @Test
    @DisplayName("Enforces organization monthly WhatsApp quota and per-student fair-usage caps (2 on Mini, 3 on Pro)")
    void shouldEnforceOrgAndPerStudentWhatsAppQuotas() {
        EntitlementContext miniExhaustedOrg = new EntitlementContext(
                PlanTier.MINI,
                SeatBracket.SEATS_1_50,
                SubscriptionStatus.ACTIVE,
                NOW.minus(10, ChronoUnit.DAYS),
                null,
                NOW.plus(20, ChronoUnit.DAYS),
                200,
                200,
                1,
                1
        );
        EntitlementDecision orgLimitDecision = service.checkFeatureEntitlement(
                miniExhaustedOrg, FeatureKey.WHATSAPP_RECEIPT, 0, NOW);
        assertThat(orgLimitDecision.allowed()).isFalse();
        assertThat(orgLimitDecision.reason()).isEqualTo(DenialReason.ORG_WA_QUOTA_EXCEEDED);

        EntitlementContext miniActiveOrg = new EntitlementContext(
                PlanTier.MINI,
                SeatBracket.SEATS_1_50,
                SubscriptionStatus.ACTIVE,
                NOW.minus(10, ChronoUnit.DAYS),
                null,
                NOW.plus(20, ChronoUnit.DAYS),
                200,
                50,
                1,
                1
        );
        assertThat(service.checkFeatureEntitlement(miniActiveOrg, FeatureKey.WHATSAPP_RECEIPT, 1, NOW).allowed())
                .isTrue();
        EntitlementDecision miniStudentCap = service.checkFeatureEntitlement(
                miniActiveOrg, FeatureKey.WHATSAPP_DUE, 2, NOW);
        assertThat(miniStudentCap.allowed()).isFalse();
        assertThat(miniStudentCap.reason()).isEqualTo(DenialReason.STUDENT_WA_CAP_EXCEEDED);

        EntitlementContext proActiveOrg = new EntitlementContext(
                PlanTier.PRO,
                SeatBracket.SEATS_1_50,
                SubscriptionStatus.ACTIVE,
                NOW.minus(10, ChronoUnit.DAYS),
                null,
                NOW.plus(20, ChronoUnit.DAYS),
                300,
                50,
                3,
                5
        );
        assertThat(service.checkFeatureEntitlement(proActiveOrg, FeatureKey.WHATSAPP_EXPIRY, 2, NOW).allowed())
                .isTrue();
        EntitlementDecision proStudentCap = service.checkFeatureEntitlement(
                proActiveOrg, FeatureKey.WHATSAPP_EXPIRY, 3, NOW);
        assertThat(proStudentCap.allowed()).isFalse();
        assertThat(proStudentCap.reason()).isEqualTo(DenialReason.STUDENT_WA_CAP_EXCEEDED);
    }

    @Test
    @DisplayName("Past-due, grace-readonly, canceled, and expired-period subscriptions deny paid features")
    void shouldDenyPaidFeaturesWhenSubscriptionInactive() {
        for (SubscriptionStatus status : new SubscriptionStatus[]{
                SubscriptionStatus.PAST_DUE,
                SubscriptionStatus.GRACE_READONLY,
                SubscriptionStatus.CANCELED
        }) {
            EntitlementContext inactiveCtx = new EntitlementContext(
                    PlanTier.PRO,
                    SeatBracket.SEATS_1_50,
                    status,
                    NOW.minus(40, ChronoUnit.DAYS),
                    null,
                    NOW.plus(10, ChronoUnit.DAYS),
                    300,
                    0,
                    1,
                    1
            );
            EntitlementDecision decision = service.checkFeatureEntitlement(
                    inactiveCtx, FeatureKey.WHATSAPP_RECEIPT, NOW);
            assertThat(decision.allowed()).isFalse();
            assertThat(decision.reason()).isEqualTo(DenialReason.SUBSCRIPTION_INACTIVE);
        }

        EntitlementContext lapsedPeriodCtx = new EntitlementContext(
                PlanTier.PRO,
                SeatBracket.SEATS_1_50,
                SubscriptionStatus.ACTIVE,
                NOW.minus(40, ChronoUnit.DAYS),
                null,
                NOW.minusSeconds(1),
                300,
                0,
                1,
                1
        );
        EntitlementDecision lapsedDecision = service.checkFeatureEntitlement(
                lapsedPeriodCtx, FeatureKey.FINANCIAL_REPORTS, NOW);
        assertThat(lapsedDecision.allowed()).isFalse();
        assertThat(lapsedDecision.reason()).isEqualTo(DenialReason.SUBSCRIPTION_PERIOD_EXPIRED);
    }

    @Test
    @DisplayName("Detects seat bracket transition and calculates Meta WhatsApp utility cost incl. 18% GST")
    void shouldDetectBracketTransitionAndUtilityCost() {
        SeatBracketTransition transition = service.evaluateSeatBracketTransition(
                PlanTier.PRO,
                BillingCycle.MONTHLY,
                SeatBracket.SEATS_1_50,
                55
        );

        assertThat(transition.bracketChanged()).isTrue();
        assertThat(transition.upgradedBracket()).isTrue();
        assertThat(transition.currentBracket()).isEqualTo(SeatBracket.SEATS_51_100);
        assertThat(transition.newQuote().amountInr()).isEqualByComparingTo("399.00");
        assertThat(transition.newQuote().waMonthlyQuota()).isEqualTo(600);

        BigDecimal costFor5000 = service.calculateWhatsAppUtilityCostInr(5000);
        assertThat(costFor5000).isEqualByComparingTo("678.50");
    }
}
