package com.librarysaas.security.exception;

import com.librarysaas.domain.service.PricingEntitlementService.EntitlementDecision;
import lombok.Getter;

@Getter
public class FeatureNotEntitledException extends RuntimeException {
    private final EntitlementDecision decision;

    public FeatureNotEntitledException(EntitlementDecision decision) {
        super(decision.message());
        this.decision = decision;
    }
}
