package com.librarysaas.api;

import com.librarysaas.domain.entity.Expense;
import com.librarysaas.domain.enums.ExpenseCategory;
import com.librarysaas.domain.enums.PaymentMode;
import com.librarysaas.security.annotation.RequiresFeature;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.service.ExpenseService;
import com.librarysaas.service.ExpenseService.ExpenseAnalyticsResponse;
import com.librarysaas.service.ExpenseService.ExpenseRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/expenses")
@RequiredArgsConstructor
public class ExpenseController {

    private final ExpenseService expenseService;

    public record ExpensePayload(
            @NotBlank String title,
            @NotNull ExpenseCategory category,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotNull PaymentMode paymentMode,
            @NotNull LocalDate expenseDate,
            String notes
    ) {
    }

    @GetMapping
    @RequiresPermission("EXPENSE_VIEW")
    @RequiresFeature("EXPENSE_TRACKER")
    public ResponseEntity<ExpenseAnalyticsResponse> listAndAnalyze(
            @RequestParam(required = false) String month
    ) {
        YearMonth ym = (month != null && !month.isBlank()) ? YearMonth.parse(month) : null;
        return ResponseEntity.ok(expenseService.getExpensesAndAnalytics(ym));
    }

    @PostMapping
    @RequiresPermission("EXPENSE_CREATE")
    @RequiresFeature("EXPENSE_TRACKER")
    public ResponseEntity<Expense> create(@Valid @RequestBody ExpensePayload body) {
        Expense created = expenseService.createExpense(new ExpenseRequest(
                body.title(), body.category(), body.amount(),
                body.paymentMode(), body.expenseDate(), body.notes()));
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    @RequiresPermission("EXPENSE_CREATE")
    @RequiresFeature("EXPENSE_TRACKER")
    public ResponseEntity<Expense> update(
            @PathVariable UUID id,
            @Valid @RequestBody ExpensePayload body
    ) {
        return ResponseEntity.ok(expenseService.updateExpense(id, new ExpenseRequest(
                body.title(), body.category(), body.amount(),
                body.paymentMode(), body.expenseDate(), body.notes())));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("EXPENSE_CREATE")
    @RequiresFeature("EXPENSE_TRACKER")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        expenseService.deleteExpense(id);
        return ResponseEntity.noContent().build();
    }
}
