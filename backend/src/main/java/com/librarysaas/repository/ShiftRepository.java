package com.librarysaas.repository;

import com.librarysaas.domain.entity.Shift;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShiftRepository extends JpaRepository<Shift, UUID> {
    List<Shift> findByOrganizationIdAndBranchIdAndActiveTrueOrderByStartTimeAsc(UUID organizationId, UUID branchId);
    List<Shift> findByOrganizationIdAndBranchIdOrderByStartTimeAsc(UUID organizationId, UUID branchId);
    Optional<Shift> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
}
