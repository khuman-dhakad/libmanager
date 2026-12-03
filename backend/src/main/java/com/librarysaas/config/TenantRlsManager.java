package com.librarysaas.config;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.hibernate.Session;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Executes database work inside a transaction with PostgreSQL RLS session variables
 * ({@code app.current_org_id}, {@code app.current_branch_id}, {@code app.bypass_rls})
 * and Hibernate branch filters synchronized cleanly.
 */
@Component
@RequiredArgsConstructor
public class TenantRlsManager {

    private final JdbcTemplate jdbcTemplate;
    private final EntityManager entityManager;
    private final PlatformTransactionManager transactionManager;

    public <T> T executeInTenantTransaction(UUID organizationId, UUID branchId, Supplier<T> work) {
        Objects.requireNonNull(organizationId, "organizationId must not be null");
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        return TenantContext.runWithTenant(organizationId, branchId, () -> tx.execute(status -> {
            applySessionVariables(organizationId.toString(), branchId != null ? branchId.toString() : "", false);
            if (branchId != null) {
                Session session = entityManager.unwrap(Session.class);
                session.enableFilter("branchFilter").setParameter("branchId", branchId);
            }
            return work.get();
        }));
    }

    public <T> T executeBypassingRls(Supplier<T> work) {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        return TenantContext.runBypassingTenant(() -> tx.execute(status -> {
            applySessionVariables("", "", true);
            return work.get();
        }));
    }

    private void applySessionVariables(String orgId, String branchId, boolean bypassRls) {
        jdbcTemplate.queryForObject(
                "SELECT set_config('app.current_org_id', ?, true), "
                        + "set_config('app.current_branch_id', ?, true), "
                        + "set_config('app.bypass_rls', ?, true)",
                (rs, rowNum) -> null,
                orgId,
                branchId,
                Boolean.toString(bypassRls)
        );
    }
}
