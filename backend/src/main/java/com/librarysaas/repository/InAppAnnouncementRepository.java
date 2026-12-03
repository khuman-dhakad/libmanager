package com.librarysaas.repository;

import com.librarysaas.domain.entity.InAppAnnouncement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InAppAnnouncementRepository extends JpaRepository<InAppAnnouncement, UUID> {
    List<InAppAnnouncement> findTop50ByOrganizationIdAndBranchIdOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId);
}
