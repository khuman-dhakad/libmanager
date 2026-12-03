package com.librarysaas.domain.service;

import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.enums.BillingCycle;
import com.librarysaas.domain.enums.FeatureKey;
import com.librarysaas.domain.enums.PlanTier;
import com.librarysaas.domain.enums.SeatBracket;
import com.librarysaas.domain.enums.SubscriptionStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Pure deterministic SaaS Pricing, Seat-Bracket Scaling, WhatsApp Utility Quota,
 * and 30-Day Pro Trial Entitlement Engine.
 *
 * <p>Implements the exact unit-economics pricing blueprint:
 * <ul>
 *   <li>1–50 Seats: Basic ₹59/mo (₹590/yr, 0 WA) | Mini ₹159/mo (₹1,590/yr, 200 WA) | Pro ₹349/mo (₹3,490/yr, 300 WA)</li>
 *   <li>51–100 Seats: Basic ₹99/mo (₹990/yr, 0 WA) | Mini ₹199/mo (₹1,990/yr, 400 WA) | Pro ₹399/mo (₹3,990/yr, 600 WA)</li>
 *   <li>101–200 Seats: Basic ₹149/mo (₹1,490/yr, 0 WA) | Mini ₹269/mo (₹2,690/yr, 800 WA) | Pro ₹499/mo (₹4,990/yr, 1,200 WA)</li>
 *   <li>201+ Seats: Basic ₹199/mo (₹1,990/yr, 0 WA) | Mini ₹349/mo (₹3,490/yr, 1,200 WA) | Pro ₹599/mo (₹5,990/yr, 1,800 WA)</li>
 * </ul>
 */
@Service
public class PricingEntitlementService {

    public static final int TRIAL_DURATION_DAYS = 30;
    public static final int YEARLY_CYCLE_MULTIPLIER = 10;
    public static final int MINI_MAX_WA_MSGS_PER_STUDENT_PER_MONTH = 2;
    public static final int PRO_MAX_WA_MSGS_PER_STUDENT_PER_MONTH = 3;

    public static final BigDecimal WA_UTILITY_BASE_RATE_INR = new BigDecimal("0.1150");
    public static final BigDecimal WA_UTILITY_RATE_INCL_GST_INR = new BigDecimal("0.1357");

    private static final Map<SeatBracket, Map<PlanTier, BracketPlanSpec>> PRICING_TABLE = buildPricingTable();

    public record BracketPlanSpec(int monthlyPriceInr, int yearlyPriceInr, int waMonthlyQuota) {
    }

    public record PricingQuote(
            PlanTier planTier,
            BillingCycle billingCycle,
            SeatBracket seatBracket,
            int totalActiveSeats,
            BigDecimal amountInr,
            BigDecimal monthlyEquivalentInr,
            int waMonthlyQuota,
            int perStudentMonthlyWaCap
    ) {
    }

    public record EntitlementContext(
            PlanTier planTier,
            SeatBracket seatBracket,
            SubscriptionStatus subscriptionStatus,
            Instant createdAt,
            Instant trialEndsAt,
            Instant currentPeriodEnd,
            int waMonthlyQuota,
            int waMonthlyUsed,
            int activeBranchCount,
            int activeStaffCount
    ) {
        public static EntitlementContext fromOrganization(
                Organization org,
                int activeBranchCount,
                int activeStaffCount
        ) {
            Objects.requireNonNull(org, "organization must not be null");
            return new EntitlementContext(
                    org.getPlanTier(),
                    org.getSeatBracket(),
                    org.getSubscriptionStatus(),
                    org.getCreatedAt(),
                    org.getTrialEndsAt(),
                    org.getCurrentPeriodEnd(),
                    org.getWaMonthlyQuota(),
                    org.getWaMonthlyUsed(),
                    activeBranchCount,
                    activeStaffCount
            );
        }
    }

    public enum DenialReason {
        ALLOWED,
        TRIAL_EXPIRED,
        SUBSCRIPTION_INACTIVE,
        SUBSCRIPTION_PERIOD_EXPIRED,
        PLAN_UPGRADE_REQUIRED,
        ORG_WA_QUOTA_EXCEEDED,
        STUDENT_WA_CAP_EXCEEDED,
        BRANCH_LIMIT_REACHED,
        STAFF_LIMIT_REACHED
    }

    public record EntitlementDecision(
            boolean allowed,
            PlanTier effectiveTier,
            boolean trialActive,
            boolean trialExpired,
            DenialReason reason,
            String message
    ) {
        public static EntitlementDecision allow(PlanTier effectiveTier, boolean trialActive) {
            return new EntitlementDecision(true, effectiveTier, trialActive, false, DenialReason.ALLOWED, "Allowed");
        }

        public static EntitlementDecision deny(
                PlanTier effectiveTier,
                boolean trialActive,
                boolean trialExpired,
                DenialReason reason,
                String message
        ) {
            return new EntitlementDecision(false, effectiveTier, trialActive, trialExpired, reason, message);
        }
    }

    public record EffectiveTierResolution(
            PlanTier effectiveTier,
            boolean trialActive,
            boolean trialExpired,
            boolean subscriptionActive
    ) {
    }

    public record SeatBracketTransition(
            SeatBracket previousBracket,
            SeatBracket currentBracket,
            boolean bracketChanged,
            boolean upgradedBracket,
            PricingQuote newQuote
    ) {
    }

    public SeatBracket resolveSeatBracket(int totalActiveSeats) {
        return SeatBracket.fromSeatCount(totalActiveSeats);
    }

    public PricingQuote calculatePricingQuote(
            PlanTier planTier,
            BillingCycle billingCycle,
            int totalActiveSeats
    ) {
        Objects.requireNonNull(planTier, "planTier must not be null");
        Objects.requireNonNull(billingCycle, "billingCycle must not be null");

        SeatBracket bracket = resolveSeatBracket(totalActiveSeats);
        if (planTier == PlanTier.TRIAL) {
            BracketPlanSpec proSpec = PRICING_TABLE.get(bracket).get(PlanTier.PRO);
            return new PricingQuote(
                    PlanTier.TRIAL,
                    billingCycle,
                    bracket,
                    totalActiveSeats,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    proSpec.waMonthlyQuota(),
                    PRO_MAX_WA_MSGS_PER_STUDENT_PER_MONTH
            );
        }

        BracketPlanSpec spec = PRICING_TABLE.get(bracket).get(planTier);
        int amount = billingCycle == BillingCycle.YEARLY ? spec.yearlyPriceInr() : spec.monthlyPriceInr();
        int perStudentCap = switch (planTier) {
            case BASIC -> 0;
            case MINI -> MINI_MAX_WA_MSGS_PER_STUDENT_PER_MONTH;
            case PRO, TRIAL -> PRO_MAX_WA_MSGS_PER_STUDENT_PER_MONTH;
        };

        return new PricingQuote(
                planTier,
                billingCycle,
                bracket,
                totalActiveSeats,
                BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP),
                BigDecimal.valueOf(spec.monthlyPriceInr()).setScale(2, RoundingMode.HALF_UP),
                spec.waMonthlyQuota(),
                perStudentCap
        );
    }

    public EffectiveTierResolution resolveEffectiveTier(EntitlementContext context, Instant now) {
        Objects.requireNonNull(context, "context must not be null");
        Objects.requireNonNull(now, "now must not be null");

        if (context.planTier() == PlanTier.TRIAL || context.subscriptionStatus() == SubscriptionStatus.TRIALING) {
            Instant trialEndsAt = context.trialEndsAt();
            if (trialEndsAt == null && context.createdAt() != null) {
                trialEndsAt = context.createdAt().plus(TRIAL_DURATION_DAYS, ChronoUnit.DAYS);
            }
            if (trialEndsAt != null && !now.isAfter(trialEndsAt)) {
                return new EffectiveTierResolution(PlanTier.PRO, true, false, true);
            }
            return new EffectiveTierResolution(PlanTier.BASIC, false, true, false);
        }

        SubscriptionStatus status = context.subscriptionStatus();
        if (status == SubscriptionStatus.PAST_DUE
                || status == SubscriptionStatus.GRACE_READONLY
                || status == SubscriptionStatus.CANCELED) {
            return new EffectiveTierResolution(PlanTier.BASIC, false, false, false);
        }

        if (context.currentPeriodEnd() != null && now.isAfter(context.currentPeriodEnd())) {
            return new EffectiveTierResolution(PlanTier.BASIC, false, false, false);
        }

        return new EffectiveTierResolution(context.planTier(), false, false, true);
    }

    public EntitlementDecision checkFeatureEntitlement(
            EntitlementContext context,
            FeatureKey feature,
            Instant now
    ) {
        return checkFeatureEntitlement(context, feature, 0, now);
    }

    public EntitlementDecision checkFeatureEntitlement(
            EntitlementContext context,
            FeatureKey feature,
            int studentMonthlyWaSent,
            Instant now
    ) {
        Objects.requireNonNull(context, "context must not be null");
        Objects.requireNonNull(feature, "feature must not be null");
        Objects.requireNonNull(now, "now must not be null");
        if (studentMonthlyWaSent < 0) {
            throw new IllegalArgumentException("studentMonthlyWaSent cannot be negative: " + studentMonthlyWaSent);
        }

        EffectiveTierResolution resolution = resolveEffectiveTier(context, now);
        PlanTier effectiveTier = resolution.effectiveTier();

        if (resolution.trialExpired()) {
            return EntitlementDecision.deny(
                    effectiveTier,
                    false,
                    true,
                    DenialReason.TRIAL_EXPIRED,
                    "30-day Pro trial has expired. Upgrade to Basic, Mini, or Pro to unlock paid features."
            );
        }

        if (!resolution.subscriptionActive()) {
            DenialReason reason = context.currentPeriodEnd() != null && now.isAfter(context.currentPeriodEnd())
                    ? DenialReason.SUBSCRIPTION_PERIOD_EXPIRED
                    : DenialReason.SUBSCRIPTION_INACTIVE;
            return EntitlementDecision.deny(
                    effectiveTier,
                    false,
                    false,
                    reason,
                    "Subscription is inactive (" + context.subscriptionStatus() + "). Renew to restore paid features."
            );
        }

        return switch (feature) {
            case WHATSAPP_RECEIPT, WHATSAPP_DUE -> evaluateWhatsAppEntitlement(
                    context, effectiveTier, resolution.trialActive(), false, studentMonthlyWaSent);
            case WHATSAPP_EXPIRY -> evaluateWhatsAppEntitlement(
                    context, effectiveTier, resolution.trialActive(), true, studentMonthlyWaSent);
            case FINANCIAL_REPORTS, EXPENSE_TRACKER, CUSTOM_KYC_FIELDS -> {
                if (effectiveTier == PlanTier.MINI || effectiveTier == PlanTier.PRO) {
                    yield EntitlementDecision.allow(effectiveTier, resolution.trialActive());
                }
                yield EntitlementDecision.deny(
                        effectiveTier,
                        resolution.trialActive(),
                        false,
                        DenialReason.PLAN_UPGRADE_REQUIRED,
                        feature.name() + " requires Mini or Pro plan."
                );
            }
            case MULTI_BRANCH -> {
                if (effectiveTier == PlanTier.PRO) {
                    yield EntitlementDecision.allow(effectiveTier, resolution.trialActive());
                }
                yield EntitlementDecision.deny(
                        effectiveTier,
                        resolution.trialActive(),
                        false,
                        DenialReason.BRANCH_LIMIT_REACHED,
                        "Multi-branch support requires the Pro plan (Basic/Mini support 1 branch)."
                );
            }
            case MULTI_STAFF -> {
                if (effectiveTier == PlanTier.PRO) {
                    yield EntitlementDecision.allow(effectiveTier, resolution.trialActive());
                }
                yield EntitlementDecision.deny(
                        effectiveTier,
                        resolution.trialActive(),
                        false,
                        DenialReason.STAFF_LIMIT_REACHED,
                        "Multi-staff logins require the Pro plan (Basic/Mini support 1 admin only)."
                );
            }
        };
    }

    public boolean canAddBranch(EntitlementContext context, Instant now) {
        EffectiveTierResolution resolution = resolveEffectiveTier(context, now);
        if (!resolution.subscriptionActive()) {
            return false;
        }
        return resolution.effectiveTier() == PlanTier.PRO || context.activeBranchCount() < 1;
    }

    public boolean canAddStaffMember(EntitlementContext context, Instant now) {
        EffectiveTierResolution resolution = resolveEffectiveTier(context, now);
        if (!resolution.subscriptionActive()) {
            return false;
        }
        return resolution.effectiveTier() == PlanTier.PRO || context.activeStaffCount() < 1;
    }

    public SeatBracketTransition evaluateSeatBracketTransition(
            PlanTier currentPlanTier,
            BillingCycle billingCycle,
            SeatBracket recordedBracket,
            int totalActiveSeats
    ) {
        Objects.requireNonNull(currentPlanTier, "currentPlanTier must not be null");
        Objects.requireNonNull(billingCycle, "billingCycle must not be null");
        Objects.requireNonNull(recordedBracket, "recordedBracket must not be null");

        SeatBracket newBracket = resolveSeatBracket(totalActiveSeats);
        PricingQuote newQuote = calculatePricingQuote(currentPlanTier, billingCycle, totalActiveSeats);
        boolean changed = newBracket != recordedBracket;
        boolean upgraded = newBracket.ordinal() > recordedBracket.ordinal();

        return new SeatBracketTransition(recordedBracket, newBracket, changed, upgraded, newQuote);
    }

    public BigDecimal calculateWhatsAppUtilityCostInr(int messageCount) {
        if (messageCount < 0) {
            throw new IllegalArgumentException("messageCount cannot be negative: " + messageCount);
        }
        return WA_UTILITY_RATE_INCL_GST_INR
                .multiply(BigDecimal.valueOf(messageCount))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private EntitlementDecision evaluateWhatsAppEntitlement(
            EntitlementContext context,
            PlanTier effectiveTier,
            boolean trialActive,
            boolean proOnlyTemplate,
            int studentMonthlyWaSent
    ) {
        if (effectiveTier == PlanTier.BASIC) {
            return EntitlementDecision.deny(
                    effectiveTier,
                    trialActive,
                    false,
                    DenialReason.PLAN_UPGRADE_REQUIRED,
                    "WhatsApp automated alerts are disabled on the Basic plan."
            );
        }
        if (proOnlyTemplate && effectiveTier != PlanTier.PRO) {
            return EntitlementDecision.deny(
                    effectiveTier,
                    trialActive,
                    false,
                    DenialReason.PLAN_UPGRADE_REQUIRED,
                    "WhatsApp pre-expiry reminders require the Pro plan."
            );
        }
        if (context.waMonthlyUsed() >= context.waMonthlyQuota()) {
            return EntitlementDecision.deny(
                    effectiveTier,
                    trialActive,
                    false,
                    DenialReason.ORG_WA_QUOTA_EXCEEDED,
                    "Monthly organization WhatsApp quota exhausted (" + context.waMonthlyUsed()
                            + "/" + context.waMonthlyQuota() + ")."
            );
        }
        int perStudentCap = effectiveTier == PlanTier.PRO
                ? PRO_MAX_WA_MSGS_PER_STUDENT_PER_MONTH
                : MINI_MAX_WA_MSGS_PER_STUDENT_PER_MONTH;
        if (studentMonthlyWaSent >= perStudentCap) {
            return EntitlementDecision.deny(
                    effectiveTier,
                    trialActive,
                    false,
                    DenialReason.STUDENT_WA_CAP_EXCEEDED,
                    "Per-student monthly fair-usage WhatsApp limit reached (" + studentMonthlyWaSent
                            + "/" + perStudentCap + ")."
            );
        }
        return EntitlementDecision.allow(effectiveTier, trialActive);
    }

    private static Map<SeatBracket, Map<PlanTier, BracketPlanSpec>> buildPricingTable() {
        Map<SeatBracket, Map<PlanTier, BracketPlanSpec>> table = new EnumMap<>(SeatBracket.class);

        table.put(SeatBracket.SEATS_1_50, Map.of(
                PlanTier.BASIC, new BracketPlanSpec(59, 59 * YEARLY_CYCLE_MULTIPLIER, 0),
                PlanTier.MINI, new BracketPlanSpec(159, 159 * YEARLY_CYCLE_MULTIPLIER, 200),
                PlanTier.PRO, new BracketPlanSpec(349, 349 * YEARLY_CYCLE_MULTIPLIER, 300)
        ));

        table.put(SeatBracket.SEATS_51_100, Map.of(
                PlanTier.BASIC, new BracketPlanSpec(99, 99 * YEARLY_CYCLE_MULTIPLIER, 0),
                PlanTier.MINI, new BracketPlanSpec(199, 199 * YEARLY_CYCLE_MULTIPLIER, 400),
                PlanTier.PRO, new BracketPlanSpec(399, 399 * YEARLY_CYCLE_MULTIPLIER, 600)
        ));

        table.put(SeatBracket.SEATS_101_200, Map.of(
                PlanTier.BASIC, new BracketPlanSpec(149, 149 * YEARLY_CYCLE_MULTIPLIER, 0),
                PlanTier.MINI, new BracketPlanSpec(269, 269 * YEARLY_CYCLE_MULTIPLIER, 800),
                PlanTier.PRO, new BracketPlanSpec(499, 499 * YEARLY_CYCLE_MULTIPLIER, 1200)
        ));

        table.put(SeatBracket.SEATS_201_PLUS, Map.of(
                PlanTier.BASIC, new BracketPlanSpec(199, 199 * YEARLY_CYCLE_MULTIPLIER, 0),
                PlanTier.MINI, new BracketPlanSpec(349, 349 * YEARLY_CYCLE_MULTIPLIER, 1200),
                PlanTier.PRO, new BracketPlanSpec(599, 599 * YEARLY_CYCLE_MULTIPLIER, 1800)
        ));

        return Map.copyOf(table);
    }
}
