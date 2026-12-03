package com.librarysaas.repository;

import com.librarysaas.domain.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    Optional<Payment> findByIdAndStudentId(UUID id, UUID studentId);
    List<Payment> findByOrganizationIdAndBranchIdAndStudentIdOrderByPaymentDateDesc(
            UUID organizationId, UUID branchId, UUID studentId);
    List<Payment> findByStudentIdOrderByPaymentDateDesc(UUID studentId);
    Optional<Payment> findTopByOrganizationIdAndBranchIdAndStudentIdOrderByPaymentDateDesc(
            UUID organizationId, UUID branchId, UUID studentId);
}
