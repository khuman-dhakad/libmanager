package com.librarysaas.domain.entity;

import com.librarysaas.domain.enums.AttendanceSource;
import com.librarysaas.domain.enums.EnrollmentType;
import com.librarysaas.domain.util.UuidV7;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "attendance_logs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttendanceLog extends BranchScopedEntity {

    @Id
    @GeneratedValue
    @UuidV7
    private UUID id;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", insertable = false, updatable = false)
    private Student student;

    @Column(name = "seat_id")
    private UUID seatId;

    @Column(name = "shift_id")
    private UUID shiftId;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "enrollment_type", nullable = false, length = 16)
    private EnrollmentType enrollmentType = EnrollmentType.FIXED;

    @Column(name = "attendance_date", nullable = false)
    private LocalDate attendanceDate;

    @Column(name = "check_in_at", nullable = false)
    private Instant checkInAt;

    @Column(name = "check_out_at")
    private Instant checkOutAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 24)
    private AttendanceSource source;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (checkInAt == null) {
            checkInAt = now;
        }
        if (createdAt == null) {
            createdAt = now;
        }
    }
}
