package com.librarysaas.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

import java.util.UUID;

/**
 * Base mapped superclass enforcing Hibernate {@code @TenantId} organization discrimination.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class TenantScopedEntity {

    @TenantId
    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;
}
