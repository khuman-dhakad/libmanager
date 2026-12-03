package com.librarysaas.repository;

import com.librarysaas.domain.entity.AttendanceLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface AttendanceLogRepository extends JpaRepository<AttendanceLog, UUID> {
    Optional<AttendanceLog> findByBranchIdAndStudentIdAndAttendanceDateAndShiftId(
            UUID branchId, UUID studentId, LocalDate attendanceDate, UUID shiftId);
    Optional<AttendanceLog> findFirstByBranchIdAndStudentIdAndAttendanceDateAndShiftIdIsNull(
            UUID branchId, UUID studentId, LocalDate attendanceDate);
    long countByOrganizationIdAndBranchIdAndAttendanceDate(
            UUID organizationId, UUID branchId, LocalDate attendanceDate);
}
