package com.librarysaas.security;

import com.librarysaas.config.TenantContext;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Zero-trust ThreadLocal holder storing the full {@link TenantPrincipal} for the active request
 * or background scope, kept strictly synchronized with {@link TenantContext} for Hibernate {@code @TenantId}.
 */
public final class TenantContextHolder {

    private static final ThreadLocal<TenantPrincipal> HOLDER = new ThreadLocal<>();

    private TenantContextHolder() {
    }

    public static void set(TenantPrincipal principal) {
        Objects.requireNonNull(principal, "principal must not be null");
        HOLDER.set(principal);
        if (principal.bypassRls()) {
            TenantContext.setBypass(true);
        } else if (principal.organizationId() != null) {
            TenantContext.set(principal.organizationId(), principal.branchId());
        } else {
            TenantContext.clear();
        }
    }

    public static TenantPrincipal get() {
        return HOLDER.get();
    }

    public static TenantPrincipal requireAuthenticated() {
        TenantPrincipal principal = HOLDER.get();
        if (principal == null || principal.userId() == null || principal.organizationId() == null) {
            throw new IllegalStateException("No authenticated tenant principal bound to current thread");
        }
        return principal;
    }

    public static UUID getUserId() {
        TenantPrincipal p = HOLDER.get();
        return p != null ? p.userId() : null;
    }

    public static UUID getOrganizationId() {
        TenantPrincipal p = HOLDER.get();
        return p != null ? p.organizationId() : TenantContext.getOrganizationId();
    }

    public static UUID getBranchId() {
        TenantPrincipal p = HOLDER.get();
        return p != null ? p.branchId() : TenantContext.getBranchId();
    }

    public static MembershipRole getRole() {
        TenantPrincipal p = HOLDER.get();
        return p != null ? p.role() : null;
    }

    public static Set<PermissionKey> getPermissions() {
        TenantPrincipal p = HOLDER.get();
        return p != null ? p.permissions() : Set.of();
    }

    public static boolean isBypassEnabled() {
        TenantPrincipal p = HOLDER.get();
        return (p != null && p.bypassRls()) || TenantContext.isBypassEnabled();
    }

    public static void clear() {
        HOLDER.remove();
        TenantContext.clear();
    }

    public static <T> T runBypassingRls(Supplier<T> action) {
        TenantPrincipal previous = HOLDER.get();
        TenantContext.ContextSnapshot previousCtx = TenantContext.get();
        HOLDER.set(new TenantPrincipal(
                previous != null ? previous.userId() : null,
                null,
                null,
                previous != null ? previous.role() : null,
                Set.of(),
                previous != null && previous.superAdmin(),
                true,
                previous != null ? previous.clientIp() : null
        ));
        TenantContext.setBypass(true);
        try {
            return action.get();
        } finally {
            restore(previous, previousCtx);
        }
    }

    public static <T> T runWithPrincipal(TenantPrincipal principal, Supplier<T> action) {
        TenantPrincipal previous = HOLDER.get();
        TenantContext.ContextSnapshot previousCtx = TenantContext.get();
        set(principal);
        try {
            return action.get();
        } finally {
            restore(previous, previousCtx);
        }
    }

    private static void restore(TenantPrincipal previous, TenantContext.ContextSnapshot previousCtx) {
        if (previous == null) {
            HOLDER.remove();
        } else {
            HOLDER.set(previous);
        }
        if (previousCtx == null) {
            TenantContext.clear();
        } else if (previousCtx.bypassRls()) {
            TenantContext.setBypass(true);
        } else if (previousCtx.organizationId() != null) {
            TenantContext.set(previousCtx.organizationId(), previousCtx.branchId());
        } else {
            TenantContext.clear();
        }
    }
}
