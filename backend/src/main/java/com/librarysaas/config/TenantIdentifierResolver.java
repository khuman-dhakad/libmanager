package com.librarysaas.config;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Integrates Hibernate 6 {@code @TenantId} discriminator isolation with {@link TenantContext}.
 * Fails closed to {@link #UNSET_TENANT_ID} unless a tenant context or explicit root bypass is active.
 */
@Component
public class TenantIdentifierResolver
        implements CurrentTenantIdentifierResolver<UUID>, HibernatePropertiesCustomizer {

    public static final UUID UNSET_TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000000");
    public static final UUID ROOT_BYPASS_TENANT_ID = UUID.fromString("ffffffff-ffff-7fff-bfff-ffffffffffff");

    @Override
    public UUID resolveCurrentTenantIdentifier() {
        if (TenantContext.isBypassEnabled()) {
            return ROOT_BYPASS_TENANT_ID;
        }
        UUID orgId = TenantContext.getOrganizationId();
        return orgId != null ? orgId : UNSET_TENANT_ID;
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }

    @Override
    public boolean isRoot(UUID tenantId) {
        return ROOT_BYPASS_TENANT_ID.equals(tenantId);
    }

    @Override
    public void customize(Map<String, Object> hibernateProperties) {
        hibernateProperties.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
    }
}
