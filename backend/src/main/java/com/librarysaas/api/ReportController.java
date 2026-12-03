package com.librarysaas.api;

import com.librarysaas.security.annotation.RequiresFeature;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.service.ReportingService;
import com.librarysaas.service.ReportingService.DailyActionReportResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportingService reportingService;

    @GetMapping("/daily")
    @RequiresPermission("REPORTS_VIEW")
    public ResponseEntity<DailyActionReportResponse> getDailyReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return ResponseEntity.ok(reportingService.getDailyActionReport(date));
    }

    @GetMapping("/daily/export")
    @RequiresPermission("REPORTS_EXPORT")
    @RequiresFeature("FINANCIAL_REPORTS")
    public ResponseEntity<?> exportDailyReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "pdf") String format
    ) {
        if ("csv".equalsIgnoreCase(format)) {
            StreamingResponseBody stream = outputStream -> {
                try (OutputStreamWriter writer = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8)) {
                    reportingService.exportDailyReportCsv(date, writer);
                }
            };
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"daily-report.csv\"")
                    .contentType(MediaType.parseMediaType("text/csv"))
                    .body(stream);
        }

        byte[] pdf = reportingService.exportDailyReportPdf(date);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"daily-report.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
