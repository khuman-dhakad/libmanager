package com.librarysaas.service;

import com.librarysaas.domain.entity.AttendanceLog;
import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.SeatAllocation;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.enums.AttendanceSource;
import com.librarysaas.domain.enums.EnrollmentType;
import com.librarysaas.repository.AttendanceLogRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.SeatAllocationRepository;
import com.librarysaas.repository.StudentRepository;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.TenantPrincipal;
import com.librarysaas.security.exception.ConflictException;
import com.librarysaas.security.exception.ResourceNotFoundException;
import com.librarysaas.service.StudentService.CursorPageResponse;
import com.librarysaas.service.cache.DashboardCacheInvalidator;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AttendanceService {

    public record AttendanceItem(
            UUID id,
            UUID studentId,
            String memberCode,
            String studentName,
            EnrollmentType enrollmentType,
            LocalDate attendanceDate,
            Instant checkInAt,
            Instant checkOutAt,
            AttendanceSource source,
            UUID shiftId
    ) {
    }

    private final AttendanceLogRepository attendanceLogRepository;
    private final StudentRepository studentRepository;
    private final SeatAllocationRepository seatAllocationRepository;
    private final BranchRepository branchRepository;
    private final DashboardCacheInvalidator cacheInvalidator;
    private final JdbcTemplate jdbcTemplate;

    @Transactional(readOnly = true)
    public CursorPageResponse<AttendanceItem> listAttendance(
            LocalDate date,
            UUID shiftId,
            EnrollmentType enrollmentType,
            String search,
            UUID cursor,
            int limit
    ) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        int safeLimit = Math.min(Math.max(limit, 1), 100);
        LocalDate targetDate = date != null ? date : LocalDate.now(DashboardCacheInvalidator.IST);

        StringBuilder sql = new StringBuilder("""
                SELECT a.id, a.student_id, s.member_code, s.name AS student_name,
                       a.enrollment_type, a.attendance_date, a.check_in_at, a.check_out_at,
                       a.source, a.shift_id
                FROM attendance_logs a
                JOIN students s ON s.id = a.student_id
                WHERE a.organization_id = ? AND a.branch_id = ? AND a.attendance_date = ?
                """);
        List<Object> params = new ArrayList<>();
        params.add(principal.organizationId());
        params.add(principal.branchId());
        params.add(targetDate);

        if (shiftId != null) {
            sql.append(" AND a.shift_id = ?");
            params.add(shiftId);
        }
        if (enrollmentType != null) {
            sql.append(" AND a.enrollment_type = ?");
            params.add(enrollmentType.name());
        }
        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim() + "%";
            sql.append(" AND (s.name ILIKE ? OR s.phone ILIKE ? OR s.member_code ILIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (cursor != null) {
            sql.append(" AND a.id < ?");
            params.add(cursor);
        }

        sql.append(" ORDER BY a.id DESC LIMIT ?");
        params.add(safeLimit + 1);

        List<AttendanceItem> rows = jdbcTemplate.query(sql.toString(), (rs, rowNum) -> {
            String shiftStr = rs.getString("shift_id");
            return new AttendanceItem(
                    UUID.fromString(rs.getString("id")),
                    UUID.fromString(rs.getString("student_id")),
                    rs.getString("member_code"),
                    rs.getString("student_name"),
                    EnrollmentType.valueOf(rs.getString("enrollment_type")),
                    rs.getObject("attendance_date", LocalDate.class),
                    rs.getTimestamp("check_in_at").toInstant(),
                    rs.getTimestamp("check_out_at") != null ? rs.getTimestamp("check_out_at").toInstant() : null,
                    AttendanceSource.valueOf(rs.getString("source")),
                    shiftStr != null ? UUID.fromString(shiftStr) : null
            );
        }, params.toArray());

        boolean hasMore = rows.size() > safeLimit;
        List<AttendanceItem> page = hasMore ? rows.subList(0, safeLimit) : rows;
        return new CursorPageResponse<>(page, hasMore ? page.getLast().id() : null, hasMore);
    }

    @Transactional
    public AttendanceLog checkIn(UUID studentId, UUID shiftId, AttendanceSource source) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        UUID orgId = principal.organizationId();
        UUID branchId = principal.branchId();
        return recordCheckInInternal(orgId, branchId, studentId, shiftId, source);
    }

    @Transactional
    public AttendanceLog checkInStudentByQr(
            UUID orgId,
            UUID branchId,
            UUID studentId,
            UUID shiftId,
            String qrToken
    ) {
        Branch branch = branchRepository.findByIdAndOrganizationId(branchId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        LocalDate todayIst = LocalDate.now(DashboardCacheInvalidator.IST);
        String expectedToken = computeDailyQrToken(branch, todayIst);
        if (qrToken == null || !MessageDigest.isEqual(
                expectedToken.getBytes(StandardCharsets.UTF_8),
                qrToken.trim().getBytes(StandardCharsets.UTF_8))) {
            throw new ConflictException("Invalid or expired daily branch QR check-in token");
        }
        return recordCheckInInternal(orgId, branchId, studentId, shiftId, AttendanceSource.QR_SCAN);
    }

    @Transactional
    public AttendanceLog checkOut(UUID studentId, UUID shiftId) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        LocalDate todayIst = LocalDate.now(DashboardCacheInvalidator.IST);
        AttendanceLog logEntry = (shiftId != null
                ? attendanceLogRepository.findByBranchIdAndStudentIdAndAttendanceDateAndShiftId(
                principal.branchId(), studentId, todayIst, shiftId)
                : attendanceLogRepository.findFirstByBranchIdAndStudentIdAndAttendanceDateAndShiftIdIsNull(
                principal.branchId(), studentId, todayIst))
                .orElseThrow(() -> new ResourceNotFoundException("No check-in found for today"));

        logEntry.setCheckOutAt(Instant.now());
        AttendanceLog saved = attendanceLogRepository.save(logEntry);
        cacheInvalidator.invalidateBranch(principal.organizationId(), principal.branchId());
        return saved;
    }

    @Transactional(readOnly = true)
    public void streamAttendanceCsv(LocalDate date, Writer writer) throws IOException {
        List<AttendanceItem> rows = listAttendance(date, null, null, null, null, 1000).items();
        try (CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT.builder()
                .setHeader("MemberCode", "StudentName", "EnrollmentType", "Date", "CheckInAt", "CheckOutAt", "Source")
                .build())) {
            for (AttendanceItem row : rows) {
                printer.printRecord(
                        row.memberCode(),
                        row.studentName(),
                        row.enrollmentType().name(),
                        row.attendanceDate(),
                        row.checkInAt(),
                        row.checkOutAt() != null ? row.checkOutAt() : "",
                        row.source().name()
                );
            }
        }
    }

    @Transactional(readOnly = true)
    public String getTodaysBranchQrToken() {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        Branch branch = branchRepository.findByIdAndOrganizationId(principal.branchId(), principal.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
        return computeDailyQrToken(branch, LocalDate.now(DashboardCacheInvalidator.IST));
    }

    public String computeDailyQrToken(Branch branch, LocalDate dateIst) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(branch.getQrCheckinSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] sig = mac.doFinal((branch.getId() + ":" + dateIst).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(sig).substring(0, 32);
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Failed to compute daily branch QR token", ex);
        }
    }

    private AttendanceLog recordCheckInInternal(
            UUID orgId,
            UUID branchId,
            UUID studentId,
            UUID shiftId,
            AttendanceSource source
    ) {
        Student student = studentRepository.findByIdAndOrganizationIdAndBranchId(studentId, orgId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found: " + studentId));
        LocalDate todayIst = LocalDate.now(DashboardCacheInvalidator.IST);

        var existing = shiftId != null
                ? attendanceLogRepository.findByBranchIdAndStudentIdAndAttendanceDateAndShiftId(
                branchId, studentId, todayIst, shiftId)
                : attendanceLogRepository.findFirstByBranchIdAndStudentIdAndAttendanceDateAndShiftIdIsNull(
                branchId, studentId, todayIst);
        if (existing.isPresent()) {
            throw new ConflictException("Student has already checked in for this date and shift");
        }

        List<SeatAllocation> currentAllocs = seatAllocationRepository
                .findByOrganizationIdAndBranchIdAndStudentIdAndCurrentTrue(orgId, branchId, studentId);
        UUID seatId = currentAllocs.stream()
                .filter(a -> shiftId == null || shiftId.equals(a.getShiftId()))
                .map(SeatAllocation::getSeatId)
                .findFirst()
                .orElse(null);

        AttendanceLog logEntry = AttendanceLog.builder()
                .studentId(studentId)
                .seatId(seatId)
                .shiftId(shiftId)
                .enrollmentType(student.getEnrollmentType())
                .attendanceDate(todayIst)
                .checkInAt(Instant.now())
                .source(source)
                .build();
        logEntry.setOrganizationId(orgId);
        logEntry.setBranchId(branchId);
        AttendanceLog saved = attendanceLogRepository.save(logEntry);
        cacheInvalidator.invalidateBranch(orgId, branchId);
        return saved;
    }
}
