package com.librarysaas.service;

import com.librarysaas.domain.entity.Expense;
import com.librarysaas.domain.enums.ExpenseCategory;
import com.librarysaas.domain.enums.PaymentMode;
import com.librarysaas.repository.ExpenseRepository;
import com.librarysaas.security.AuditLogService;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.exception.ResourceNotFoundException;
import com.librarysaas.service.cache.DashboardCacheInvalidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ExpenseService {

    public record ExpenseRequest(
            String title,
            ExpenseCategory category,
            BigDecimal amount,
            PaymentMode paymentMode,
            LocalDate expenseDate,
            String notes
    ) {
    }

    public record ExpenseTrendPoint(String month, BigDecimal total) {
    }

    public record ExpenseAnalyticsResponse(
            BigDecimal thisMonthExpense,
            BigDecimal totalExpenses,
            long transactionCount,
            ExpenseCategory topCategory,
            List<ExpenseTrendPoint> expenseTrend,
            Map<PaymentMode, BigDecimal> paymentBreakdown,
            List<Expense> items
    ) {
    }

    private final ExpenseRepository expenseRepository;
    private final AuditLogService auditLogService;

    @Transactional
    public Expense createExpense(ExpenseRequest req) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        Expense expense = Expense.builder()
                .title(req.title().trim())
                .category(req.category())
                .amount(req.amount())
                .paymentMode(req.paymentMode())
                .expenseDate(req.expenseDate())
                .notes(req.notes())
                .createdByUserId(principal.userId())
                .build();
        expense.setOrganizationId(principal.organizationId());
        expense.setBranchId(principal.branchId());
        Expense saved = expenseRepository.save(expense);
        auditLogService.recordCurrentContext(
                "EXPENSE_CREATED", "EXPENSE", saved.getId(),
                null, Map.of("title", saved.getTitle(), "amount", saved.getAmount()));
        return saved;
    }

    @Transactional
    public Expense updateExpense(UUID id, ExpenseRequest req) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        Expense expense = expenseRepository.findByIdAndOrganizationIdAndBranchId(
                        id, principal.organizationId(), principal.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found: " + id));
        BigDecimal oldAmount = expense.getAmount();
        expense.setTitle(req.title().trim());
        expense.setCategory(req.category());
        expense.setAmount(req.amount());
        expense.setPaymentMode(req.paymentMode());
        expense.setExpenseDate(req.expenseDate());
        expense.setNotes(req.notes());
        Expense saved = expenseRepository.save(expense);
        auditLogService.recordCurrentContext(
                "EXPENSE_UPDATED", "EXPENSE", saved.getId(),
                Map.of("amount", oldAmount), Map.of("amount", saved.getAmount()));
        return saved;
    }

    @Transactional
    public void deleteExpense(UUID id) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        Expense expense = expenseRepository.findByIdAndOrganizationIdAndBranchId(
                        id, principal.organizationId(), principal.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found: " + id));
        expenseRepository.delete(expense);
        auditLogService.recordCurrentContext(
                "EXPENSE_DELETED", "EXPENSE", id,
                Map.of("title", expense.getTitle(), "amount", expense.getAmount()), null);
    }

    @Transactional(readOnly = true)
    public ExpenseAnalyticsResponse getExpensesAndAnalytics(YearMonth month) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        YearMonth targetMonth = month != null ? month : YearMonth.now(DashboardCacheInvalidator.IST);
        LocalDate sixMonthsAgo = targetMonth.minusMonths(5).atDay(1);
        LocalDate monthStart = targetMonth.atDay(1);
        LocalDate monthEnd = targetMonth.atEndOfMonth();

        List<Expense> sixMonthItems = expenseRepository
                .findByOrganizationIdAndBranchIdAndExpenseDateBetweenOrderByExpenseDateDescCreatedAtDesc(
                        principal.organizationId(), principal.branchId(), sixMonthsAgo, monthEnd);

        List<Expense> monthItems = sixMonthItems.stream()
                .filter(e -> !e.getExpenseDate().isBefore(monthStart) && !e.getExpenseDate().isAfter(monthEnd))
                .toList();

        BigDecimal thisMonthTotal = BigDecimal.ZERO;
        Map<ExpenseCategory, BigDecimal> byCategory = new EnumMap<>(ExpenseCategory.class);
        Map<PaymentMode, BigDecimal> byMode = new EnumMap<>(PaymentMode.class);

        for (Expense e : monthItems) {
            thisMonthTotal = thisMonthTotal.add(e.getAmount());
            byCategory.merge(e.getCategory(), e.getAmount(), BigDecimal::add);
            byMode.merge(e.getPaymentMode(), e.getAmount(), BigDecimal::add);
        }

        BigDecimal totalAll = sixMonthItems.stream()
                .map(Expense::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        ExpenseCategory topCategory = byCategory.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(null);

        Map<YearMonth, BigDecimal> trendMap = new java.util.LinkedHashMap<>();
        for (int i = 5; i >= 0; i--) {
            trendMap.put(targetMonth.minusMonths(i), BigDecimal.ZERO);
        }
        for (Expense e : sixMonthItems) {
            YearMonth ym = YearMonth.from(e.getExpenseDate());
            if (trendMap.containsKey(ym)) {
                trendMap.put(ym, trendMap.get(ym).add(e.getAmount()));
            }
        }
        List<ExpenseTrendPoint> trend = trendMap.entrySet().stream()
                .map(e -> new ExpenseTrendPoint(e.getKey().toString(), e.getValue()))
                .toList();

        return new ExpenseAnalyticsResponse(
                thisMonthTotal,
                totalAll,
                monthItems.size(),
                topCategory,
                trend,
                byMode,
                monthItems
        );
    }
}
