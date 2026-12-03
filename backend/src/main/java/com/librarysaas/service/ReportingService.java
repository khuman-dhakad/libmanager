package com.librarysaas.service;

import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.enums.PaymentMode;
import com.librarysaas.domain.enums.TransactionType;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.exception.ResourceNotFoundException;
import com.librarysaas.service.cache.DashboardCacheInvalidator;
import com.librarysaas.service.receipt.PdfReceiptService;
import com.librarysaas.service.receipt.PdfReceiptService.DailyActivityItem;
import com.librarysaas.service.receipt.PdfReceiptService.DailyReportPdfData;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReportingService {

    private static final ZoneOffset IST_OFFSET = ZoneOffset.ofHoursMinutes(5, 30);
    private static final DateTimeFormatter IST_TIME_FMT =
            DateTimeFormatter.ofPattern("hh:mm a").withZone(DashboardCacheInvalidator.IST);

    public record DailyActionReportResponse(
            LocalDate date,
            BigDecimal todaysCollection,
            BigDecimal duePaid,
            long subscriptionRenew,
            long newStudents,
            long subscriptionEnded,
            List<DailyActivityItem> activities
    ) {
    }

    public record WeeklyRevenuePoint(int weekNumber, BigDecimal revenue) {
    }

    public record RevenueTransactionItem(
            UUID paymentId,
            String receiptNumber,
            UUID studentId,
            String memberCode,
            String studentName,
            TransactionType transactionType,
            BigDecimal amountPaid,
            BigDecimal feeDue,
            PaymentMode paymentMode,
            Instant paymentDate
    ) {
    }

    public record MonthlyRevenueSummaryResponse(
            YearMonth month,
            BigDecimal totalRevenue,
            BigDecimal upiPayment,
            BigDecimal cashPayment,
            Map<PaymentMode, BigDecimal> paymentSourceBreakdown,
            List<WeeklyRevenuePoint> weeklyRevenueSeries,
            List<RevenueTransactionItem> transactions
    ) {
    }

    private final BranchRepository branchRepository;
    private final PdfReceiptService pdfReceiptService;
    private final JdbcTemplate jdbcTemplate;

    @Transactional(readOnly = true)
    public DailyActionReportResponse getDailyActionReport(LocalDate date) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();
        LocalDate targetDate = date != null ? date : LocalDate.now(DashboardCacheInvalidator.IST);
        OffsetDateTime start = targetDate.atStartOfDay().atOffset(IST_OFFSET);
        OffsetDateTime end = targetDate.plusDays(1).atStartOfDay().atOffset(IST_OFFSET);

        BigDecimal todaysCollection = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount_paid), 0) FROM payments "
                        + "WHERE organization_id = ? AND branch_id = ? AND payment_date >= ? AND payment_date < ?",
                BigDecimal.class, orgId, branchId, start, end);

        BigDecimal duePaid = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount_paid), 0) FROM payments "
                        + "WHERE organization_id = ? AND branch_id = ? AND transaction_type = 'DUE_CLEARANCE' "
                        + "AND payment_date >= ? AND payment_date < ?",
                BigDecimal.class, orgId, branchId, start, end);

        Long renewals = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payments "
                        + "WHERE organization_id = ? AND branch_id = ? AND transaction_type = 'RENEWAL' "
                        + "AND payment_date >= ? AND payment_date < ?",
                Long.class, orgId, branchId, start, end);

        Long newStudents = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM students "
                        + "WHERE organization_id = ? AND branch_id = ? AND deleted_at IS NULL "
                        + "AND created_at >= ? AND created_at < ?",
                Long.class, orgId, branchId, start, end);

        Long subscriptionEnded = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM students "
                        + "WHERE organization_id = ? AND branch_id = ? AND deleted_at IS NULL AND end_date = ?",
                Long.class, orgId, branchId, targetDate);

        List<DailyActivityItem> activities = jdbcTemplate.query(
                "SELECT created_at, action, entity_type, entity_id FROM audit_logs "
                        + "WHERE organization_id = ? AND (branch_id = ? OR branch_id IS NULL) "
                        + "AND created_at >= ? AND created_at < ? ORDER BY created_at DESC LIMIT 200",
                (rs, rowNum) -> new DailyActivityItem(
                        IST_TIME_FMT.format(rs.getTimestamp("created_at").toInstant()),
                        rs.getString("action"),
                        rs.getString("entity_type") + " (" + rs.getString("entity_id") + ")"
                ),
                orgId, branchId, start, end
        );

        return new DailyActionReportResponse(
                targetDate,
                todaysCollection != null ? todaysCollection : BigDecimal.ZERO,
                duePaid != null ? duePaid : BigDecimal.ZERO,
                renewals != null ? renewals : 0L,
                newStudents != null ? newStudents : 0L,
                subscriptionEnded != null ? subscriptionEnded : 0L,
                activities
        );
    }

    @Transactional(readOnly = true)
    public byte[] exportDailyReportPdf(LocalDate date) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        Branch branch = branchRepository.findByIdAndOrganizationId(principal.branchId(), principal.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        DailyActionReportResponse report = getDailyActionReport(date);
        return pdfReceiptService.renderDailyActionReportPdf(new DailyReportPdfData(
                branch,
                report.date(),
                report.todaysCollection(),
                report.duePaid(),
                report.subscriptionRenew(),
                report.newStudents(),
                report.subscriptionEnded(),
                report.activities()
        ));
    }

    @Transactional(readOnly = true)
    public void exportDailyReportCsv(LocalDate date, Writer writer) throws IOException {
        DailyActionReportResponse report = getDailyActionReport(date);
        try (CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                .setHeader("Date", "TimeIST", "Action", "Details")
                .build())) {
            printer.printRecord(report.date(), "-", "SUMMARY_COLLECTION", report.todaysCollection());
            printer.printRecord(report.date(), "-", "SUMMARY_DUE_PAID", report.duePaid());
            printer.printRecord(report.date(), "-", "SUMMARY_RENEWALS", report.subscriptionRenew());
            printer.printRecord(report.date(), "-", "SUMMARY_NEW_STUDENTS", report.newStudents());
            printer.printRecord(report.date(), "-", "SUMMARY_ENDED", report.subscriptionEnded());
            for (DailyActivityItem item : report.activities()) {
                printer.printRecord(report.date(), item.timeIst(), item.action(), item.details());
            }
        }
    }

    @Transactional(readOnly = true)
    public MonthlyRevenueSummaryResponse getMonthlyRevenueSummary(YearMonth month, String search) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        YearMonth target = month != null ? month : YearMonth.now(DashboardCacheInvalidator.IST);
        OffsetDateTime start = target.atDay(1).atStartOfDay().atOffset(IST_OFFSET);
        OffsetDateTime end = target.plusMonths(1).atDay(1).atStartOfDay().atOffset(IST_OFFSET);

        StringBuilder sql = new StringBuilder("""
                SELECT p.id, p.receipt_number, p.student_id, s.member_code, s.name AS student_name,
                       p.transaction_type, p.amount_paid, p.fee_due, p.payment_mode, p.payment_date
                FROM payments p
                JOIN students s ON s.id = p.student_id
                WHERE p.organization_id = ? AND p.branch_id = ?
                  AND p.payment_date >= ? AND p.payment_date < ?
                """);
        List<Object> params = new ArrayList<>();
        params.add(principal.organizationId());
        params.add(principal.branchId());
        params.add(start);
        params.add(end);

        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim() + "%";
            sql.append(" AND (s.name ILIKE ? OR s.phone ILIKE ? OR s.member_code ILIKE ? OR p.receipt_number ILIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY p.payment_date DESC");

        List<RevenueTransactionItem> txs = jdbcTemplate.query(sql.toString(), (rs, rowNum) -> new RevenueTransactionItem(
                UUID.fromString(rs.getString("id")),
                rs.getString("receipt_number"),
                UUID.fromString(rs.getString("student_id")),
                rs.getString("member_code"),
                rs.getString("student_name"),
                TransactionType.valueOf(rs.getString("transaction_type")),
                rs.getBigDecimal("amount_paid"),
                rs.getBigDecimal("fee_due"),
                PaymentMode.valueOf(rs.getString("payment_mode")),
                rs.getTimestamp("payment_date").toInstant()
        ), params.toArray());

        BigDecimal totalRevenue = BigDecimal.ZERO;
        Map<PaymentMode, BigDecimal> byMode = new EnumMap<>(PaymentMode.class);
        for (PaymentMode pm : PaymentMode.values()) {
            byMode.put(pm, BigDecimal.ZERO);
        }
        BigDecimal[] weeks = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};

        for (RevenueTransactionItem tx : txs) {
            totalRevenue = totalRevenue.add(tx.amountPaid());
            byMode.merge(tx.paymentMode(), tx.amountPaid(), BigDecimal::add);
            int dayOfMonth = tx.paymentDate().atZone(DashboardCacheInvalidator.IST).getDayOfMonth();
            int weekIdx = Math.min(4, (dayOfMonth - 1) / 7);
            weeks[weekIdx] = weeks[weekIdx].add(tx.amountPaid());
        }

        List<WeeklyRevenuePoint> weeklySeries = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            weeklySeries.add(new WeeklyRevenuePoint(i + 1, weeks[i]));
        }

        return new MonthlyRevenueSummaryResponse(
                target,
                totalRevenue,
                byMode.get(PaymentMode.UPI),
                byMode.get(PaymentMode.CASH),
                byMode,
                weeklySeries,
                txs
        );
    }
}
