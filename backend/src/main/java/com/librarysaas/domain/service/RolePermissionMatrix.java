package com.librarysaas.domain.service;

import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Deterministic RBAC permission matrix across ORG_OWNER, BRANCH_ADMIN, and STAFF_OPERATOR
 * with per-membership JSONB override evaluation.
 */
public final class RolePermissionMatrix {

    private static final Map<MembershipRole, Set<PermissionKey>> ROLE_DEFAULTS;

    static {
        EnumMap<MembershipRole, Set<PermissionKey>> map = new EnumMap<>(MembershipRole.class);

        map.put(MembershipRole.ORG_OWNER, Collections.unmodifiableSet(EnumSet.allOf(PermissionKey.class)));

        map.put(MembershipRole.BRANCH_ADMIN, Collections.unmodifiableSet(EnumSet.of(
                PermissionKey.ORG_MANAGE_STAFF,
                PermissionKey.BRANCH_SETTINGS_UPDATE,
                PermissionKey.SEAT_LAYOUT_MANAGE,
                PermissionKey.SHIFT_MANAGE,
                PermissionKey.STUDENT_CREATE,
                PermissionKey.STUDENT_UPDATE,
                PermissionKey.STUDENT_DELETE,
                PermissionKey.STUDENT_APPROVE_QR,
                PermissionKey.ALLOCATION_ASSIGN_OR_SHIFT,
                PermissionKey.PAYMENT_RECORD,
                PermissionKey.PAYMENT_VIEW_HISTORY,
                PermissionKey.ATTENDANCE_MARK,
                PermissionKey.EXPENSE_CREATE,
                PermissionKey.EXPENSE_VIEW,
                PermissionKey.REPORTS_VIEW,
                PermissionKey.REPORTS_EXPORT,
                PermissionKey.AUDIT_LOGS_VIEW
        )));

        map.put(MembershipRole.STAFF_OPERATOR, Collections.unmodifiableSet(EnumSet.of(
                PermissionKey.STUDENT_CREATE,
                PermissionKey.STUDENT_UPDATE,
                PermissionKey.STUDENT_APPROVE_QR,
                PermissionKey.ALLOCATION_ASSIGN_OR_SHIFT,
                PermissionKey.PAYMENT_RECORD,
                PermissionKey.ATTENDANCE_MARK
        )));

        ROLE_DEFAULTS = Collections.unmodifiableMap(map);
    }

    private RolePermissionMatrix() {
    }

    public static Set<PermissionKey> defaultPermissionsFor(MembershipRole role) {
        Objects.requireNonNull(role, "role must not be null");
        return ROLE_DEFAULTS.get(role);
    }

    public static boolean hasPermission(
            MembershipRole role,
            Map<String, Boolean> jsonbOverrides,
            PermissionKey permission
    ) {
        Objects.requireNonNull(role, "role must not be null");
        Objects.requireNonNull(permission, "permission must not be null");

        if (role == MembershipRole.ORG_OWNER) {
            return true;
        }
        if (jsonbOverrides != null && jsonbOverrides.containsKey(permission.name())) {
            return Boolean.TRUE.equals(jsonbOverrides.get(permission.name()));
        }
        return ROLE_DEFAULTS.getOrDefault(role, Set.of()).contains(permission);
    }
}
