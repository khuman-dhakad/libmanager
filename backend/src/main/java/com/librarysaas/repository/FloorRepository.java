package com.librarysaas.repository;

import com.librarysaas.domain.entity.Floor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FloorRepository extends JpaRepository<Floor, UUID> {
    List<Floor> findByOrganizationIdAndBranchIdOrderBySortOrderAscCreatedAtAsc(UUID organizationId, UUID branchId);
    Optional<Floor> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    boolean existsByBranchIdAndPrefix(UUID branchId, String prefix);
}
