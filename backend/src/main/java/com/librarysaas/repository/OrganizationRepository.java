package com.librarysaas.repository;

import com.librarysaas.domain.entity.Organization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {
    Optional<Organization> findByOwnerUserId(UUID ownerUserId);
}
