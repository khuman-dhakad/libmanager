package com.librarysaas.repository;

import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.enums.ApprovalStatus;
import com.librarysaas.domain.enums.StudentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudentRepository extends JpaRepository<Student, UUID> {
    Optional<Student> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    Optional<Student> findByIdAndOrganizationId(UUID id, UUID organizationId);
    List<Student> findByPhoneAndDeletedAtIsNull(String phone);
    List<Student> findByOrganizationIdAndBranchIdAndApprovalStatusOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, ApprovalStatus approvalStatus);
    long countByOrganizationIdAndBranchId(UUID organizationId, UUID branchId);
    long countByOrganizationIdAndBranchIdAndStatus(UUID organizationId, UUID branchId, StudentStatus status);
    long countByOrganizationIdAndBranchIdAndApprovalStatus(
            UUID organizationId, UUID branchId, ApprovalStatus approvalStatus);
    boolean existsByBranchIdAndMemberCode(UUID branchId, String memberCode);

    @Query("""
            SELECT COUNT(s) FROM Student s
            WHERE s.organizationId = :orgId AND s.branchId = :branchId
            """)
    long countAllInBranch(@Param("orgId") UUID orgId, @Param("branchId") UUID branchId);
}
