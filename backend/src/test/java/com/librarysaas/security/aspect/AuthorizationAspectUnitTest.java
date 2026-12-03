package com.librarysaas.security.aspect;

import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;
import com.librarysaas.domain.enums.PlanTier;
import com.librarysaas.domain.enums.SeatBracket;
import com.librarysaas.domain.enums.SubscriptionStatus;
import com.librarysaas.domain.service.PricingEntitlementService;
import com.librarysaas.domain.service.RolePermissionMatrix;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.OrganizationRepository;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.annotation.RequiresFeature;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.security.exception.FeatureNotEntitledException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthorizationAspectUnitTest {

    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private BranchRepository branchRepository;
    @Mock
    private BranchMembershipRepository branchMembershipRepository;

    private ProtectedActions proxy;

    static class ProtectedActions {
        @RequiresPermission("STUDENT_DELETE")
        public String deleteStudent() {
            return "deleted";
        }

        @RequiresFeature("WHATSAPP_RECEIPT")
        public String dispatchReceipt() {
            return "sent";
        }
    }

    @BeforeEach
    void setUp() {
        AuthorizationAspect aspect = new AuthorizationAspect(
                new PricingEntitlementService(),
                organizationRepository,
                branchRepository,
                branchMembershipRepository
        );
        AspectJProxyFactory factory = new AspectJProxyFactory(new ProtectedActions());
        factory.addAspect(aspect);
        proxy = factory.getProxy();
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void shouldEnforceRbacPermissionAndFeatureGatingViaAop() {
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();

        TenantPrincipal staff = new TenantPrincipal(
                UUID.randomUUID(), orgId, branchId, MembershipRole.STAFF_OPERATOR,
                RolePermissionMatrix.defaultPermissionsFor(MembershipRole.STAFF_OPERATOR),
                false, false, "127.0.0.1");
        TenantContextHolder.set(staff);

        assertThatThrownBy(() -> proxy.deleteStudent())
                .isInstanceOf(AccessDeniedException.class);

        Organization basicOrg = Organization.builder()
                .id(orgId)
                .name("Basic Lib")
                .ownerUserId(UUID.randomUUID())
                .planTier(PlanTier.BASIC)
                .seatBracket(SeatBracket.SEATS_1_50)
                .subscriptionStatus(SubscriptionStatus.ACTIVE)
                .currentPeriodEnd(Instant.now().plus(30, ChronoUnit.DAYS))
                .waMonthlyQuota(0)
                .waMonthlyUsed(0)
                .build();
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(basicOrg));
        when(branchRepository.countByOrganizationIdAndActiveTrue(orgId)).thenReturn(1);
        when(branchMembershipRepository.countByOrganizationIdAndActiveTrue(orgId)).thenReturn(1);

        assertThatThrownBy(() -> proxy.dispatchReceipt())
                .isInstanceOf(FeatureNotEntitledException.class);

        // Upgrade to MINI + ADMIN -> both succeed
        TenantPrincipal admin = new TenantPrincipal(
                UUID.randomUUID(), orgId, branchId, MembershipRole.BRANCH_ADMIN,
                RolePermissionMatrix.defaultPermissionsFor(MembershipRole.BRANCH_ADMIN),
                false, false, "127.0.0.1");
        TenantContextHolder.set(admin);
        basicOrg.setPlanTier(PlanTier.MINI);
        basicOrg.setWaMonthlyQuota(200);

        assertThat(proxy.deleteStudent()).isEqualTo("deleted");
        assertThat(proxy.dispatchReceipt()).isEqualTo("sent");
    }
}
