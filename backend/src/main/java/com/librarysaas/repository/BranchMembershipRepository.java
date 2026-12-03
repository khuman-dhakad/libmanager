package com.librarysaas.repository;

import com.librarysaas.domain.entity.BranchMembership;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BranchMembershipRepository extends JpaRepository<BranchMembership, UUID> {
    List<BranchMembership> findByUserIdAndActiveTrueOrderByCreatedAtAsc(UUID userId);
    List<BranchMembership> findByUserIdAndOrganizationIdAndActiveTrue(UUID userId, UUID organizationId);
    int countByOrganizationIdAndActiveTrue(UUID organizationId);
}
