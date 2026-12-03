package com.librarysaas.domain.entity;

import com.librarysaas.domain.enums.StudentFormFieldRequirement;
import com.librarysaas.domain.util.UuidV7;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "branches")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Branch extends TenantScopedEntity {

    @Id
    @GeneratedValue
    @UuidV7
    private UUID id;

    @Column(name = "name", nullable = false, length = 255)
    private String name;

    @Column(name = "address", nullable = false, columnDefinition = "TEXT")
    private String address;

    @Column(name = "city", nullable = false, length = 120)
    private String city;

    @Column(name = "state", nullable = false, length = 120)
    private String state;

    @Column(name = "pincode", nullable = false, length = 10)
    private String pincode;

    @Column(name = "contact_phone", nullable = false, length = 20)
    private String contactPhone;

    @Column(name = "email", length = 255)
    private String email;

    @Builder.Default
    @Column(name = "buffer_days", nullable = false)
    private int bufferDays = 0;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "facilities", nullable = false, columnDefinition = "jsonb")
    private BranchFacilities facilities = BranchFacilities.defaults();

    @Column(name = "logo_key", columnDefinition = "TEXT")
    private String logoKey;

    @Column(name = "signature_key", columnDefinition = "TEXT")
    private String signatureKey;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "terms_and_conditions", nullable = false, columnDefinition = "jsonb")
    private List<String> termsAndConditions = new ArrayList<>();

    @Column(name = "qr_registration_slug", nullable = false, unique = true, length = 100)
    private String qrRegistrationSlug;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "student_form_config", nullable = false, columnDefinition = "jsonb")
    private Map<String, StudentFormFieldRequirement> studentFormConfig = defaultStudentFormConfig();

    @Column(name = "qr_checkin_secret", nullable = false, length = 64)
    private String qrCheckinSecret;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static Map<String, StudentFormFieldRequirement> defaultStudentFormConfig() {
        Map<String, StudentFormFieldRequirement> defaults = new LinkedHashMap<>();
        defaults.put("fatherName", StudentFormFieldRequirement.OPTIONAL);
        defaults.put("dob", StudentFormFieldRequirement.OPTIONAL);
        defaults.put("email", StudentFormFieldRequirement.OPTIONAL);
        defaults.put("address", StudentFormFieldRequirement.OPTIONAL);
        defaults.put("qualification", StudentFormFieldRequirement.OPTIONAL);
        defaults.put("examGoal", StudentFormFieldRequirement.OPTIONAL);
        defaults.put("emergencyContact", StudentFormFieldRequirement.OPTIONAL);
        defaults.put("aadhaarNumber", StudentFormFieldRequirement.OPTIONAL);
        defaults.put("photoUpload", StudentFormFieldRequirement.OPTIONAL);
        defaults.put("aadhaarDocUpload", StudentFormFieldRequirement.OPTIONAL);
        defaults.put("remarks", StudentFormFieldRequirement.OPTIONAL);
        return defaults;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
        if (facilities == null) {
            facilities = BranchFacilities.defaults();
        }
        if (termsAndConditions == null) {
            termsAndConditions = new ArrayList<>();
        }
        if (studentFormConfig == null || studentFormConfig.isEmpty()) {
            studentFormConfig = defaultStudentFormConfig();
        }
        if (qrCheckinSecret == null || qrCheckinSecret.isBlank()) {
            qrCheckinSecret = UUID.randomUUID().toString().replace("-", "")
                    + UUID.randomUUID().toString().replace("-", "");
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
