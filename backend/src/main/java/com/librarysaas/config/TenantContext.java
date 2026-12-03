package com.librarysaas.config;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Thread-scoped multi-tenant execution context holding the active organization_id,
 * optional branch_id, and explicit system bypass state.
 * Always use scoped helpers or clear() in a finally block.
 */
public final class TenantContext {

    public record ContextSnapshot(UUID organizationId, UUID branchId, boolean bypassRls) {
    }

    private static final ThreadLocal<ContextSnapshot> HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(UUID organizationId, UUID branchId) {
        Objects.requireNonNull(organizationId, "organizationId must not be null");
        HOLDER.set(new ContextSnapshot(organizationId, branchId, false));
    }

    public static void setBypass(boolean bypass) {
        ContextSnapshot current = HOLDER.get();
        if (current == null) {
            HOLDER.set(new ContextSnapshot(null, null, bypass));
        } else {
            HOLDER.set(new ContextSnapshot(current.organizationId(), current.branchId(), bypass));
        }
    }

    public static ContextSnapshot get() {
        return HOLDER.get();
    }

    public static UUID getOrganizationId() {
        ContextSnapshot snapshot = HOLDER.get();
        return snapshot != null ? snapshot.organizationId() : null;
    }

    public static UUID getBranchId() {
        ContextSnapshot snapshot = HOLDER.get();
        return snapshot != null ? snapshot.branchId() : null;
    }

    public static boolean isBypassEnabled() {
        ContextSnapshot snapshot = HOLDER.get();
        return snapshot != null && snapshot.bypassRls();
    }

    public static void clear() {
        HOLDER.remove();
    }

    public static <T> T runWithTenant(UUID organizationId, UUID branchId, Supplier<T> action) {
        ContextSnapshot previous = HOLDER.get();
        set(organizationId, branchId);
        try {
            return action.get();
        } finally {
            restore(previous);
        }
    }

    public static void runWithTenant(UUID organizationId, UUID branchId, Runnable action) {
        runWithTenant(organizationId, branchId, () -> {
            action.run();
            return null;
        });
    }

    public static <T> T runBypassingTenant(Supplier<T> action) {
        ContextSnapshot previous = HOLDER.get();
        HOLDER.set(new ContextSnapshot(null, null, true));
        try {
            return action.get();
        } finally {
            restore(previous);
        }
    }

    private static void restore(ContextSnapshot previous) {
        if (previous == null) {
            HOLDER.remove();
        } else {
            HOLDER.set(previous);
        }
    }
}
