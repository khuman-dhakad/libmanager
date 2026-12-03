package com.librarysaas.repository;

import com.librarysaas.domain.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BranchRepository extends JpaRepository<Branch, UUID> {
    List<Branch> findByOrganizationIdAndActiveTrueOrderByCreatedAtAsc(UUID organizationId);
    List<Branch> findByOrganizationIdOrderByCreatedAtAsc(UUID organizationId);
    Optional<Branch> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<Branch> findByQrRegistrationSlugAndActiveTrue(String qrRegistrationSlug);
    int countByOrganizationIdAndActiveTrue(UUID organizationId);
    boolean existsByQrRegistrationSlug(String qrRegistrationSlug);
}
