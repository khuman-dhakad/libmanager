package com.librarysaas.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.librarysaas.domain.enums.ApprovalStatus;
import com.librarysaas.domain.enums.StudentStatus;
import com.librarysaas.domain.enums.SubscriptionBucket;
import com.librarysaas.domain.service.SeatAllocationClashService;
import com.librarysaas.repository.AttendanceLogRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.SeatRepository;
import com.librarysaas.repository.StudentRepository;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.service.cache.DashboardCacheInvalidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Redis-cached (60s TTL) branch dashboard overview KPI aggregator.
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final Duration CACHE_TTL = Duration.ofSeconds(60);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final DashboardCacheInvalidator cacheInvalidator;
    private final StudentRepository studentRepository;
    private final SeatRepository seatRepository;
    private final AttendanceLogRepository attendanceLogRepository;
    private final BranchRepository branchRepository;
    private final SeatAllocationClashService clashService;
    private final JdbcTemplate jdbcTemplate;

    public record DueItem(
            UUID studentId,
            String memberCode,
            String studentName,
            String phone,
            BigDecimal dueAmount,
            String receiptNumber
    ) {
    }

    public record PendingQrItem(
            UUID studentId,
            String memberCode,
            String name,
            String phone,
            String requestedAt
    ) {
    }

    public record RecentStudentItem(
            UUID studentId,
            String memberCode,
            String name,
            String phone,
            StudentStatus status,
            LocalDate endDate
    ) {
    }

    public record MonthlyCountPoint(String month, long count) {
    }

    public record MonthlyRevenuePoint(String month, BigDecimal revenue) {
    }

    public record UpcomingSubscriptionCounts(
            long oneToThreeDays,
            long fourToFiveDays,
            long bufferDays,
            long expired
    ) {
    }

    public record DashboardOverviewResponse(
            long totalStudents,
            long activeStudents,
            long fullDayBookedSeats,
            long totalSeats,
            long todayAttendanceCount,
            long attendanceDeltaVsYesterday,
            BigDecimal todayRevenue,
            BigDecimal revenueDeltaVsYesterday,
            BigDecimal paymentDueTotal,
            List<DueItem> dueList,
            List<PendingQrItem> pendingQrRequests,
            List<RecentStudentItem> recentStudents,
            List<MonthlyCountPoint> monthlyStudentGrowth,
            List<MonthlyRevenuePoint> revenueLast3Months,
            UpcomingSubscriptionCounts upcomingSubscriptionEnd
    ) {
    }

    @Transactional(readOnly = true)
    public DashboardOverviewResponse getOverview() {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();
        LocalDate todayIst = LocalDate.now(DashboardCacheInvalidator.IST);
        String cacheKey = cacheInvalidator.overviewKey(orgId, branchId, todayIst);

        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached, DashboardOverviewResponse.class);
            } catch (JsonProcessingException ignored) {
                redisTemplate.delete(cacheKey);
            }
        }

        DashboardOverviewResponse computed = computeOverview(orgId, branchId, todayIst);
        try {
            redisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(computed), CACHE_TTL);
        } catch (JsonProcessingException ignored) {
            // Skip cache write on serialization edge cases
        }
        return computed;
    }

    private DashboardOverviewResponse computeOverview(UUID orgId, UUID branchId, LocalDate todayIst) {
        long totalStudents = studentRepository.countByOrganizationIdAndBranchId(orgId, branchId);
        long activeStudents = studentRepository.countByOrganizationIdAndBranchIdAndStatus(
                orgId, branchId, StudentStatus.ACTIVE);
        long totalSeats = seatRepository.countByOrganizationIdAndBranchIdAndActiveTrue(orgId, branchId);

        Long fullDaySeats = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT sa.seat_id) FROM seat_allocations sa "
                        + "WHERE sa.organization_id = ? AND sa.branch_id = ? AND sa.is_current = true "
                        + "AND sa.seat_id IS NOT NULL AND sa.start_date <= ? AND sa.end_date >= ? "
                        + "AND sa.time_windows @> int4multirange(int4range(0, 1440, '[)'))",
                Long.class, orgId, branchId, todayIst, todayIst);

        LocalDate yesterday = todayIst.minusDays(1);
        long todayAttendance = attendanceLogRepository.countByOrganizationIdAndBranchIdAndAttendanceDate(
                orgId, branchId, todayIst);
        long yesterdayAttendance = attendanceLogRepository.countByOrganizationIdAndBranchIdAndAttendanceDate(
                orgId, branchId, yesterday);

        OffsetDateTime todayStart = todayIst.atStartOfDay().atOffset(ZoneOffset.ofHoursMinutes(5, 30));
        OffsetDateTime tomorrowStart = todayIst.plusDays(1).atStartOfDay().atOffset(ZoneOffset.ofHoursMinutes(5, 30));
        OffsetDateTime yesterdayStart = yesterday.atStartOfDay().atOffset(ZoneOffset.ofHoursMinutes(5, 30));

        BigDecimal todayRevenue = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount_paid), 0) FROM payments "
                        + "WHERE organization_id = ? AND branch_id = ? AND payment_date >= ? AND payment_date < ?",
                BigDecimal.class, orgId, branchId, todayStart, tomorrowStart);

        BigDecimal yesterdayRevenue = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount_paid), 0) FROM payments "
                        + "WHERE organization_id = ? AND branch_id = ? AND payment_date >= ? AND payment_date < ?",
                BigDecimal.class, orgId, branchId, yesterdayStart, todayStart);

        List<DueItem> dueList = jdbcTemplate.query(
                "SELECT DISTINCT ON (p.student_id) s.id, s.member_code, s.name, s.phone, p.fee_due, p.receipt_number "
                        + "FROM payments p JOIN students s ON s.id = p.student_id "
                        + "WHERE p.organization_id = ? AND p.branch_id = ? AND s.deleted_at IS NULL "
                        + "ORDER BY p.student_id, p.payment_date DESC",
                (rs, rowNum) -> new DueItem(
                        UUID.fromString(rs.getString("id")),
                        rs.getString("member_code"),
                        rs.getString("name"),
                        rs.getString("phone"),
                        rs.getBigDecimal("fee_due"),
                        rs.getString("receipt_number")
                ),
                orgId, branchId
        ).stream().filter(d -> d.dueAmount().compareTo(BigDecimal.ZERO) > 0).toList();

        BigDecimal paymentDueTotal = dueList.stream()
                .map(DueItem::dueAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<PendingQrItem> pendingQr = studentRepository
                .findByOrganizationIdAndBranchIdAndApprovalStatusOrderByCreatedAtDesc(
                        orgId, branchId, ApprovalStatus.PENDING)
                .stream()
                .limit(20)
                .map(s -> new PendingQrItem(
                        s.getId(), s.getMemberCode(), s.getName(), s.getPhone(), s.getCreatedAt().toString()))
                .toList();

        List<RecentStudentItem> recentStudents = jdbcTemplate.query(
                "SELECT id, member_code, name, phone, status, end_date FROM students "
                        + "WHERE organization_id = ? AND branch_id = ? AND deleted_at IS NULL "
                        + "ORDER BY created_at DESC LIMIT 10",
                (rs, rowNum) -> new RecentStudentItem(
                        UUID.fromString(rs.getString("id")),
                        rs.getString("member_code"),
                        rs.getString("name"),
                        rs.getString("phone"),
                        StudentStatus.valueOf(rs.getString("status")),
                        rs.getObject("end_date", LocalDate.class)
                ),
                orgId, branchId
        );

        List<MonthlyCountPoint> monthlyGrowth = jdbcTemplate.query(
                "SELECT to_char(date_trunc('month', created_at AT TIME ZONE 'Asia/Kolkata'), 'YYYY-MM') AS m, COUNT(*) AS cnt "
                        + "FROM students WHERE organization_id = ? AND branch_id = ? AND deleted_at IS NULL "
                        + "AND created_at >= (date_trunc('month', NOW() AT TIME ZONE 'Asia/Kolkata') - INTERVAL '5 months') "
                        + "GROUP BY 1 ORDER BY 1 ASC",
                (rs, rowNum) -> new MonthlyCountPoint(rs.getString("m"), rs.getLong("cnt")),
                orgId, branchId
        );

        List<MonthlyRevenuePoint> revenue3M = jdbcTemplate.query(
                "SELECT to_char(date_trunc('month', payment_date AT TIME ZONE 'Asia/Kolkata'), 'YYYY-MM') AS m, "
                        + "COALESCE(SUM(amount_paid), 0) AS rev "
                        + "FROM payments WHERE organization_id = ? AND branch_id = ? "
                        + "AND payment_date >= (date_trunc('month', NOW() AT TIME ZONE 'Asia/Kolkata') - INTERVAL '2 months') "
                        + "GROUP BY 1 ORDER BY 1 ASC",
                (rs, rowNum) -> new MonthlyRevenuePoint(rs.getString("m"), rs.getBigDecimal("rev")),
                orgId, branchId
        );

        int bufferDays = branchRepository.findByIdAndOrganizationId(branchId, orgId)
                .map(b -> b.getBufferDays())
                .orElse(0);

        List<LocalDate> endDates = jdbcTemplate.queryForList(
                "SELECT end_date FROM students WHERE organization_id = ? AND branch_id = ? "
                        + "AND deleted_at IS NULL AND end_date IS NOT NULL AND status <> 'INACTIVE'",
                LocalDate.class, orgId, branchId
        );

        long c1to3 = 0, c4to5 = 0, cBuf = 0, cExp = 0;
        for (LocalDate d : endDates) {
            SubscriptionBucket bucket = clashService.computeSubscriptionBucket(d, bufferDays, todayIst);
            switch (bucket) {
                case EXPIRING_1_TO_3_DAYS -> c1to3++;
                case EXPIRING_4_TO_5_DAYS -> c4to5++;
                case BUFFER_DAYS -> cBuf++;
                case EXPIRED -> cExp++;
                case ACTIVE -> {}
            }
        }

        return new DashboardOverviewResponse(
                totalStudents,
                activeStudents,
                fullDaySeats != null ? fullDaySeats : 0L,
                totalSeats,
                todayAttendance,
                todayAttendance - yesterdayAttendance,
                todayRevenue != null ? todayRevenue : BigDecimal.ZERO,
                (todayRevenue != null ? todayRevenue : BigDecimal.ZERO)
                        .subtract(yesterdayRevenue != null ? yesterdayRevenue : BigDecimal.ZERO),
                paymentDueTotal,
                dueList,
                pendingQr,
                recentStudents,
                monthlyGrowth,
                revenue3M,
                new UpcomingSubscriptionCounts(c1to3, c4to5, cBuf, cExp)
        );
    }
}
