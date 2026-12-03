package com.librarysaas.domain.service;

import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RolePermissionMatrixTest {

    @Test
    void shouldEnforceRoleDefaultsAndAllowGranularOverrides() {
        assertThat(RolePermissionMatrix.hasPermission(
                MembershipRole.ORG_OWNER, Map.of(PermissionKey.ORG_MANAGE_BILLING.name(), false),
                PermissionKey.ORG_MANAGE_BILLING)).isTrue();

        assertThat(RolePermissionMatrix.hasPermission(
                MembershipRole.BRANCH_ADMIN, Map.of(), PermissionKey.ORG_MANAGE_BILLING)).isFalse();
        assertThat(RolePermissionMatrix.hasPermission(
                MembershipRole.BRANCH_ADMIN, Map.of(), PermissionKey.STUDENT_DELETE)).isTrue();

        assertThat(RolePermissionMatrix.hasPermission(
                MembershipRole.STAFF_OPERATOR, Map.of(), PermissionKey.PAYMENT_RECORD)).isTrue();
        assertThat(RolePermissionMatrix.hasPermission(
                MembershipRole.STAFF_OPERATOR, Map.of(), PermissionKey.EXPENSE_CREATE)).isFalse();

        // Explicit JSONB grant / revoke override on staff
        assertThat(RolePermissionMatrix.hasPermission(
                MembershipRole.STAFF_OPERATOR,
                Map.of(PermissionKey.EXPENSE_CREATE.name(), true, PermissionKey.PAYMENT_RECORD.name(), false),
                PermissionKey.EXPENSE_CREATE)).isTrue();
        assertThat(RolePermissionMatrix.hasPermission(
                MembershipRole.STAFF_OPERATOR,
                Map.of(PermissionKey.PAYMENT_RECORD.name(), false),
                PermissionKey.PAYMENT_RECORD)).isFalse();
    }
}
