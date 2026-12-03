package com.librarysaas.security;

import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.BranchFacilities;
import com.librarysaas.domain.entity.BranchMembership;
import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.entity.User;
import com.librarysaas.domain.enums.BillingCycle;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;
import com.librarysaas.domain.enums.PlanTier;
import com.librarysaas.domain.enums.SeatBracket;
import com.librarysaas.domain.enums.SubscriptionStatus;
import com.librarysaas.domain.service.PricingEntitlementService;
import com.librarysaas.domain.service.RolePermissionMatrix;
import com.librarysaas.domain.util.UuidV7Generator;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.OrganizationRepository;
import com.librarysaas.repository.UserRepository;
import com.librarysaas.security.exception.TenantAccessDeniedException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Atomic account provisioning and membership resolution for verified OTP logins.
 * On first login, provisions User + Organization (30-day Pro TRIAL) + default Branch + ORG_OWNER membership.
 */
@Service
@RequiredArgsConstructor
public class OwnerOnboardingService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final BranchMembershipRepository branchMembershipRepository;
    private final AuditLogService auditLogService;

    @Transactional
    public TenantPrincipal findOrProvisionOwnerPrincipal(
            String normalizedPhone,
            String ownerName,
            String libraryName,
            String clientIp
    ) {
        return TenantContextHolder.runBypassingRls(() -> {
            User user = userRepository.findByPhone(normalizedPhone).orElse(null);
            if (user == null) {
                return provisionNewOwner(normalizedPhone, ownerName, libraryName, clientIp);
            }

            List<BranchMembership> memberships = branchMembershipRepository
                    .findByUserIdAndActiveTrueOrderByCreatedAtAsc(user.getId());
            if (memberships.isEmpty()) {
                throw new TenantAccessDeniedException("No active organization membership found for user");
            }

            BranchMembership primary = memberships.getFirst();
            UUID resolvedBranchId = primary.getBranchId();
            if (resolvedBranchId == null) {
                List<Branch> orgBranches = branchRepository
                        .findByOrganizationIdAndActiveTrueOrderByCreatedAtAsc(primary.getOrganizationId());
                if (!orgBranches.isEmpty()) {
                    resolvedBranchId = orgBranches.getFirst().getId();
                }
            }

            Set<PermissionKey> effectivePerms = resolveEffectivePermissions(
                    primary.getRole(), primary.getPermissions());

            return new TenantPrincipal(
                    user.getId(),
                    primary.getOrganizationId(),
                    resolvedBranchId,
                    primary.getRole(),
                    effectivePerms,
                    user.isSuperAdmin(),
                    false,
                    clientIp
            );
        });
    }

    private TenantPrincipal provisionNewOwner(
            String normalizedPhone,
            String ownerName,
            String libraryName,
            String clientIp
    ) {
        String effectiveOwnerName = (ownerName != null && !ownerName.isBlank())
                ? ownerName.trim()
                : "Library Owner";
        String effectiveOrgName = (libraryName != null && !libraryName.isBlank())
                ? libraryName.trim()
                : effectiveOwnerName + "'s Reading Library";

        User user = userRepository.save(User.builder()
                .name(effectiveOwnerName)
                .phone(normalizedPhone)
                .whatsappPhone(normalizedPhone)
                .build());

        Instant now = Instant.now();
        Organization org = organizationRepository.save(Organization.builder()
                .name(effectiveOrgName)
                .ownerUserId(user.getId())
                .planTier(PlanTier.TRIAL)
                .billingCycle(BillingCycle.MONTHLY)
                .seatBracket(SeatBracket.SEATS_1_50)
                .subscriptionStatus(SubscriptionStatus.TRIALING)
                .trialEndsAt(now.plus(PricingEntitlementService.TRIAL_DURATION_DAYS, ChronoUnit.DAYS))
                .waMonthlyQuota(300)
                .waMonthlyUsed(0)
                .build());

        Branch defaultBranch = Branch.builder()
                .name("Main Branch")
                .address("Address Pending")
                .city("City Pending")
                .state("State Pending")
                .pincode("000000")
                .contactPhone(normalizedPhone)
                .bufferDays(0)
                .facilities(BranchFacilities.defaults())
                .qrRegistrationSlug(generateUniqueSlug())
                .active(true)
                .build();
        defaultBranch.setOrganizationId(org.getId());
        defaultBranch = branchRepository.save(defaultBranch);

        BranchMembership ownerMembership = BranchMembership.builder()
                .branchId(null)
                .userId(user.getId())
                .role(MembershipRole.ORG_OWNER)
                .permissions(Map.of())
                .active(true)
                .build();
        ownerMembership.setOrganizationId(org.getId());
        branchMembershipRepository.save(ownerMembership);

        auditLogService.record(
                org.getId(),
                defaultBranch.getId(),
                user.getId(),
                clientIp,
                "OWNER_SIGNUP_TRIAL_PROVISIONED",
                "ORGANIZATION",
                org.getId(),
                null,
                Map.of(
                        "planTier", PlanTier.TRIAL.name(),
                        "subscriptionStatus", SubscriptionStatus.TRIALING.name(),
                        "defaultBranchId", defaultBranch.getId().toString()
                )
        );

        return new TenantPrincipal(
                user.getId(),
                org.getId(),
                defaultBranch.getId(),
                MembershipRole.ORG_OWNER,
                RolePermissionMatrix.defaultPermissionsFor(MembershipRole.ORG_OWNER),
                user.isSuperAdmin(),
                false,
                clientIp
        );
    }

    private String generateUniqueSlug() {
        String candidate = "lib-" + UuidV7Generator.nextUuid().toString().substring(0, 12);
        while (branchRepository.existsByQrRegistrationSlug(candidate)) {
            candidate = "lib-" + UuidV7Generator.nextUuid().toString().substring(0, 12);
        }
        return candidate;
    }

    private Set<PermissionKey> resolveEffectivePermissions(
            MembershipRole role,
            Map<String, Boolean> overrides
    ) {
        Set<PermissionKey> resolved = EnumSet.noneOf(PermissionKey.class);
        for (PermissionKey key : PermissionKey.values()) {
            if (RolePermissionMatrix.hasPermission(role, overrides, key)) {
                resolved.add(key);
            }
        }
        return Set.copyOf(resolved);
    }
}
