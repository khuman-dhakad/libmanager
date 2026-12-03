package com.librarysaas.repository;

import com.librarysaas.domain.entity.Expense;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {
    Optional<Expense> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    List<Expense> findByOrganizationIdAndBranchIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
            UUID organizationId, UUID branchId, LocalDate from, LocalDate to);
}
