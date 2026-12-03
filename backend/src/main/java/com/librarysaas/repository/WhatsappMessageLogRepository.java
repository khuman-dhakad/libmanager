package com.librarysaas.repository;

import com.librarysaas.domain.entity.WhatsappMessageLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WhatsappMessageLogRepository extends JpaRepository<WhatsappMessageLog, UUID> {
    Optional<WhatsappMessageLog> findByMetaMessageId(String metaMessageId);
    long countByOrganizationIdAndStudentIdAndCreatedAtGreaterThanEqual(
            UUID organizationId, UUID studentId, Instant monthStart);
    List<WhatsappMessageLog> findTop50ByOrganizationIdAndBranchIdOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId);
}
