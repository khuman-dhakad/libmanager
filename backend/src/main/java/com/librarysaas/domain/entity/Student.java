package com.librarysaas.domain.entity;

import com.librarysaas.domain.enums.ApprovalStatus;
import com.librarysaas.domain.enums.EnrollmentType;
import com.librarysaas.domain.enums.Gender;
import com.librarysaas.domain.enums.RegistrationSource;
import com.librarysaas.domain.enums.StudentStatus;
import com.librarysaas.domain.util.UuidV7;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "students")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Student extends BranchScopedEntity {

    @Id
    @GeneratedValue
    @UuidV7
    private UUID id;

    @Column(name = "member_code", nullable = false, length = 32)
    private String memberCode;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "phone", nullable = false, length = 20)
    private String phone;

    @Column(name = "whatsapp_phone", length = 20)
    private String whatsappPhone;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", nullable = false, length = 16)
    private Gender gender;

    @Column(name = "dob")
    private LocalDate dob;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "father_name", length = 255)
    private String fatherName;

    @Column(name = "emergency_contact", length = 20)
    private String emergencyContact;

    @Column(name = "address", columnDefinition = "TEXT")
    private String address;

    @Column(name = "qualification", length = 150)
    private String qualification;

    @Column(name = "exam_goal", length = 150)
    private String examGoal;

    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;

    @Column(name = "aadhaar_encrypted", columnDefinition = "TEXT")
    private String aadhaarEncrypted;

    @Column(name = "aadhaar_last4", length = 4)
    private String aadhaarLast4;

    @Column(name = "aadhaar_doc_key", columnDefinition = "TEXT")
    private String aadhaarDocKey;

    @Column(name = "photo_key", columnDefinition = "TEXT")
    private String photoKey;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "custom_form_config_snapshot", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> customFormConfigSnapshot = new HashMap<>();

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "enrollment_type", nullable = false, length = 16)
    private EnrollmentType enrollmentType = EnrollmentType.FIXED;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "registration_source", nullable = false, length = 16)
    private RegistrationSource registrationSource = RegistrationSource.ADMIN;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 16)
    private ApprovalStatus approvalStatus = ApprovalStatus.APPROVED;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private StudentStatus status = StudentStatus.ACTIVE;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
        if (customFormConfigSnapshot == null) {
            customFormConfigSnapshot = new HashMap<>();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
