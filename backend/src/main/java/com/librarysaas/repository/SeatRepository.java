package com.librarysaas.repository;

import com.librarysaas.domain.entity.Seat;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SeatRepository extends JpaRepository<Seat, UUID> {
    List<Seat> findByOrganizationIdAndBranchIdOrderBySeatNumberAscSeatCodeAsc(UUID organizationId, UUID branchId);
    List<Seat> findByOrganizationIdAndBranchIdAndFloorIdOrderBySeatNumberAsc(UUID organizationId, UUID branchId, UUID floorId);
    Optional<Seat> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    boolean existsByBranchIdAndSeatCode(UUID branchId, String seatCode);
    int countByOrganizationIdAndActiveTrue(UUID organizationId);
    int countByOrganizationIdAndBranchIdAndActiveTrue(UUID organizationId, UUID branchId);
}
