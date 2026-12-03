package com.librarysaas.security.aspect;

import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.enums.FeatureKey;
import com.librarysaas.domain.enums.PermissionKey;
import com.librarysaas.domain.service.PricingEntitlementService;
import com.librarysaas.domain.service.PricingEntitlementService.EntitlementContext;
import com.librarysaas.domain.service.PricingEntitlementService.EntitlementDecision;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.OrganizationRepository;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.annotation.RequiresFeature;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.security.exception.FeatureNotEntitledException;
import com.librarysaas.security.exception.TenantAccessDeniedException;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.core.annotation.Order;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Enforces {@link RequiresPermission} RBAC and {@link RequiresFeature} SaaS tier/quota gating via Spring AOP.
 */
@Aspect
@Order(5)
@Component
@RequiredArgsConstructor
public class AuthorizationAspect {

    private final PricingEntitlementService pricingEntitlementService;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final BranchMembershipRepository branchMembershipRepository;

    @Before("@annotation(requiresPermission)")
    public void enforceMethodPermission(RequiresPermission requiresPermission) {
        checkPermission(requiresPermission.value());
    }

    @Before("@within(requiresPermission) && !@annotation(com.librarysaas.security.annotation.RequiresPermission)")
    public void enforceClassPermission(RequiresPermission requiresPermission) {
        checkPermission(requiresPermission.value());
    }

    @Before("@annotation(requiresFeature)")
    public void enforceMethodFeature(RequiresFeature requiresFeature) {
        checkFeature(requiresFeature.value());
    }

    @Before("@within(requiresFeature) && !@annotation(com.librarysaas.security.annotation.RequiresFeature)")
    public void enforceClassFeature(RequiresFeature requiresFeature) {
        checkFeature(requiresFeature.value());
    }

    private void checkPermission(String permissionName) {
        TenantPrincipal principal = TenantContextHolder.get();
        if (principal == null || principal.userId() == null) {
            throw new AccessDeniedException("Authentication required");
        }
        PermissionKey key;
        try {
            key = PermissionKey.valueOf(permissionName);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Unknown permission key in @RequiresPermission: " + permissionName, ex);
        }
        if (!principal.hasPermission(key)) {
            throw new AccessDeniedException("Missing required permission: " + key.name());
        }
    }

    private void checkFeature(String featureName) {
        TenantPrincipal principal = TenantContextHolder.get();
        if (principal == null || principal.organizationId() == null) {
            throw new TenantAccessDeniedException("Active organization context required");
        }
        FeatureKey featureKey;
        try {
            featureKey = FeatureKey.valueOf(featureName);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Unknown feature key in @RequiresFeature: " + featureName, ex);
        }

        UUID orgId = principal.organizationId();
        Organization org = TenantContextHolder.runBypassingRls(() ->
                organizationRepository.findById(orgId)
                        .orElseThrow(() -> new TenantAccessDeniedException("Organization not found: " + orgId)));

        int activeBranches = TenantContextHolder.runBypassingRls(
                () -> branchRepository.countByOrganizationIdAndActiveTrue(orgId));
        int activeStaff = TenantContextHolder.runBypassingRls(
                () -> branchMembershipRepository.countByOrganizationIdAndActiveTrue(orgId));

        EntitlementContext ctx = EntitlementContext.fromOrganization(org, activeBranches, activeStaff);
        EntitlementDecision decision = pricingEntitlementService.checkFeatureEntitlement(ctx, featureKey, Instant.now());
        if (!decision.allowed()) {
            throw new FeatureNotEntitledException(decision);
        }
    }
}
