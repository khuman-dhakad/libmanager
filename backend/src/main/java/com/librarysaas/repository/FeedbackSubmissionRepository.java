package com.librarysaas.repository;

import com.librarysaas.domain.entity.FeedbackSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FeedbackSubmissionRepository extends JpaRepository<FeedbackSubmission, UUID> {
    List<FeedbackSubmission> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
}
