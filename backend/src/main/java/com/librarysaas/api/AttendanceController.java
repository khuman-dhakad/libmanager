package com.librarysaas.api;

import com.librarysaas.domain.entity.AttendanceLog;
import com.librarysaas.domain.enums.AttendanceSource;
import com.librarysaas.domain.enums.EnrollmentType;
import com.librarysaas.security.annotation.RequiresPermission;
import com.librarysaas.service.AttendanceService;
import com.librarysaas.service.AttendanceService.AttendanceItem;
import com.librarysaas.service.StudentService.CursorPageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/attendance")
@RequiredArgsConstructor
public class AttendanceController {

    private final AttendanceService attendanceService;

    public record CheckInOutPayload(
            @NotNull UUID studentId,
            UUID shiftId,
            AttendanceSource source
    ) {
    }

    @GetMapping
    @RequiresPermission("ATTENDANCE_MARK")
    public ResponseEntity<CursorPageResponse<AttendanceItem>> listAttendance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) UUID shiftId,
            @RequestParam(required = false) EnrollmentType enrollmentType,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID cursor,
            @RequestParam(defaultValue = "25") int limit
    ) {
        return ResponseEntity.ok(attendanceService.listAttendance(
                date, shiftId, enrollmentType, search, cursor, limit));
    }

    @PostMapping("/check-in")
    @RequiresPermission("ATTENDANCE_MARK")
    public ResponseEntity<AttendanceLog> checkIn(@Valid @RequestBody CheckInOutPayload body) {
        AttendanceSource src = body.source() != null ? body.source() : AttendanceSource.ADMIN_MANUAL;
        return ResponseEntity.ok(attendanceService.checkIn(body.studentId(), body.shiftId(), src));
    }

    @PostMapping("/check-out")
    @RequiresPermission("ATTENDANCE_MARK")
    public ResponseEntity<AttendanceLog> checkOut(@Valid @RequestBody CheckInOutPayload body) {
        return ResponseEntity.ok(attendanceService.checkOut(body.studentId(), body.shiftId()));
    }

    @GetMapping("/export")
    @RequiresPermission("REPORTS_EXPORT")
    public ResponseEntity<StreamingResponseBody> exportCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        StreamingResponseBody stream = outputStream -> {
            try (OutputStreamWriter writer = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8)) {
                attendanceService.streamAttendanceCsv(date, writer);
            }
        };
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"attendance-log.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(stream);
    }

    @GetMapping("/qr-token")
    @RequiresPermission("ATTENDANCE_MARK")
    public ResponseEntity<Map<String, String>> getDailyQrToken() {
        return ResponseEntity.ok(Map.of("qrToken", attendanceService.getTodaysBranchQrToken()));
    }
}
