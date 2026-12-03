package com.librarysaas.repository;

import com.librarysaas.domain.entity.BulkImportJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BulkImportJobRepository extends JpaRepository<BulkImportJob, UUID> {
    Optional<BulkImportJob> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
}
