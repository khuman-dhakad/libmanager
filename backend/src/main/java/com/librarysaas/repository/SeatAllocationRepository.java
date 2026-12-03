package com.librarysaas.repository;

import com.librarysaas.domain.entity.SeatAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface SeatAllocationRepository extends JpaRepository<SeatAllocation, UUID> {
    List<SeatAllocation> findByOrganizationIdAndBranchIdAndCurrentTrue(UUID organizationId, UUID branchId);
    List<SeatAllocation> findByOrganizationIdAndBranchIdAndStudentIdAndCurrentTrue(
            UUID organizationId, UUID branchId, UUID studentId);
    List<SeatAllocation> findByOrganizationIdAndBranchIdAndStudentIdOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, UUID studentId);
    List<SeatAllocation> findByOrganizationIdAndBranchIdAndCurrentTrueAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            UUID organizationId, UUID branchId, LocalDate targetDate1, LocalDate targetDate2);
}
