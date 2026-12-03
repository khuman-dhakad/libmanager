package com.librarysaas.api;

import com.librarysaas.security.annotation.RequiresFeature;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.service.ReportingService;
import com.librarysaas.service.ReportingService.MonthlyRevenueSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@RestController
@RequestMapping("/api/v1/revenue")
@RequiredArgsConstructor
public class RevenueController {

    private final ReportingService reportingService;

    @GetMapping("/summary")
    @RequiresPermission("REPORTS_VIEW")
    @RequiresFeature("FINANCIAL_REPORTS")
    public ResponseEntity<MonthlyRevenueSummaryResponse> getMonthlySummary(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) String search
    ) {
        YearMonth ym = (month != null && !month.isBlank()) ? YearMonth.parse(month) : null;
        return ResponseEntity.ok(reportingService.getMonthlyRevenueSummary(ym, search));
    }
}
