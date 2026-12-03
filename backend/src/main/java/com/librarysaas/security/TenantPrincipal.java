package com.librarysaas.security;

import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;

/**
 * Immutable authenticated tenant security principal bound to the current execution thread.
 * Supports both staff/owner users ({@code userId != null}) and student portal logins ({@code studentId != null}).
 */
public record TenantPrincipal(
        UUID userId,
        UUID organizationId,
        UUID branchId,
        MembershipRole role,
        Set<PermissionKey> permissions,
        boolean superAdmin,
        boolean bypassRls,
        String clientIp,
        UUID studentId
) {
    public TenantPrincipal {
        permissions = permissions == null ? Set.of() : Collections.unmodifiableSet(permissions);
    }

    public TenantPrincipal(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            MembershipRole role,
            Set<PermissionKey> permissions,
            boolean superAdmin,
            boolean bypassRls,
            String clientIp
    ) {
        this(userId, organizationId, branchId, role, permissions, superAdmin, bypassRls, clientIp, null);
    }

    public boolean isStudent() {
        return studentId != null;
    }

    public boolean hasPermission(PermissionKey permission) {
        if (isStudent()) {
            return false;
        }
        if (role == MembershipRole.ORG_OWNER || superAdmin) {
            return true;
        }
        return permissions.contains(permission);
    }
}
