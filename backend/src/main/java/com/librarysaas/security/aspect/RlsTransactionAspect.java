package com.librarysaas.security.aspect;

import com.librarysaas.config.TenantTransactionConfig;
import com.librarysaas.security.TenantContextHolder;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.hibernate.Session;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.UUID;

/**
 * Spring AOP interceptor ensuring PostgreSQL RLS session variables and Hibernate {@code branchFilter}
 * are active on every transactional service or repository execution.
 */
@Aspect
@Order(10)
@Component
@RequiredArgsConstructor
public class RlsTransactionAspect {

    private final DataSource dataSource;
    private final EntityManager entityManager;

    @Around("@within(org.springframework.transaction.annotation.Transactional) "
            + "|| @annotation(org.springframework.transaction.annotation.Transactional) "
            + "|| execution(* org.springframework.data.repository.Repository+.*(..))")
    public Object enforceRlsSessionContext(ProceedingJoinPoint joinPoint) throws Throwable {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            if (!TransactionSynchronizationManager.hasResource(TenantTransactionConfig.RLS_SESSION_MARKER)) {
                Connection connection = DataSourceUtils.getConnection(dataSource);
                try {
                    TenantTransactionConfig.applyRlsVariablesToConnection(connection);
                    TransactionSynchronizationManager.bindResource(
                            TenantTransactionConfig.RLS_SESSION_MARKER, Boolean.TRUE);
                } finally {
                    DataSourceUtils.releaseConnection(connection, dataSource);
                }
            }
            applyHibernateBranchFilterIfPresent();
        }
        return joinPoint.proceed();
    }

    private void applyHibernateBranchFilterIfPresent() {
        UUID branchId = TenantContextHolder.getBranchId();
        if (branchId != null && !TenantContextHolder.isBypassEnabled()) {
            Session session = entityManager.unwrap(Session.class);
            if (session.getEnabledFilter("branchFilter") == null) {
                session.enableFilter("branchFilter").setParameter("branchId", branchId);
            }
        }
    }
}
