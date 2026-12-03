package com.librarysaas.config;

import com.librarysaas.security.TenantContextHolder;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.transaction.TransactionManagerCustomizers;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

/**
 * Configures Spring AOP, properties binding, and a tenant-aware {@link JpaTransactionManager}
 * that pushes PostgreSQL {@code SET LOCAL app.current_org_id} immediately on every transaction begin.
 */
@Configuration
@EnableAspectJAutoProxy
@EnableTransactionManagement(order = 0)
@EnableConfigurationProperties({AppSecurityProperties.class, AppWhatsAppProperties.class, AppRazorpayProperties.class})
public class TenantTransactionConfig {

    public static final String RLS_SESSION_MARKER = TenantTransactionConfig.class.getName() + ".RLS_APPLIED";

    @Bean(name = "transactionManager")
    @Primary
    public PlatformTransactionManager transactionManager(
            EntityManagerFactory entityManagerFactory,
            DataSource dataSource,
            ObjectProvider<TransactionManagerCustomizers> customizers
    ) {
        TenantAwareJpaTransactionManager tm = new TenantAwareJpaTransactionManager(entityManagerFactory, dataSource);
        customizers.ifAvailable(c -> c.customize(tm));
        return tm;
    }

    public static void applyRlsVariablesToConnection(Connection connection) throws SQLException {
        UUID orgId = TenantContextHolder.getOrganizationId();
        UUID branchId = TenantContextHolder.getBranchId();
        boolean bypass = TenantContextHolder.isBypassEnabled();

        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT set_config('app.current_org_id', ?, true), "
                        + "set_config('app.current_branch_id', ?, true), "
                        + "set_config('app.bypass_rls', ?, true)")) {
            ps.setString(1, orgId != null ? orgId.toString() : "");
            ps.setString(2, branchId != null ? branchId.toString() : "");
            ps.setString(3, Boolean.toString(bypass));
            ps.execute();
        }
    }

    public static final class TenantAwareJpaTransactionManager extends JpaTransactionManager {

        public TenantAwareJpaTransactionManager(EntityManagerFactory emf, DataSource dataSource) {
            super(emf);
            setDataSource(dataSource);
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            super.doBegin(transaction, definition);
            DataSource ds = getDataSource();
            if (ds == null) {
                return;
            }
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                Connection conn = DataSourceUtils.getConnection(ds);
                try {
                    applyRlsVariablesToConnection(conn);
                    TransactionSynchronizationManager.bindResource(RLS_SESSION_MARKER, Boolean.TRUE);
                } catch (SQLException ex) {
                    throw new IllegalStateException("Failed to initialize PostgreSQL RLS session variables", ex);
                } finally {
                    DataSourceUtils.releaseConnection(conn, ds);
                }
            }
        }

        @Override
        protected void doCleanupAfterCompletion(Object transaction) {
            try {
                if (TransactionSynchronizationManager.hasResource(RLS_SESSION_MARKER)) {
                    TransactionSynchronizationManager.unbindResource(RLS_SESSION_MARKER);
                }
            } finally {
                super.doCleanupAfterCompletion(transaction);
            }
        }
    }
}
