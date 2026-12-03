package com.librarysaas.domain.entity;

import com.librarysaas.domain.enums.WaMessageStatus;
import com.librarysaas.domain.enums.WaTemplateCategory;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "whatsapp_message_logs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WhatsappMessageLog extends BranchScopedEntity {

    public static final BigDecimal UTILITY_COST_INCL_GST_INR = new BigDecimal("0.1357");

    @Id
    @GeneratedValue
    @UuidV7
    private UUID id;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", insertable = false, updatable = false)
    private Student student;

    @Enumerated(EnumType.STRING)
    @Column(name = "template_category", nullable = false, length = 32)
    private WaTemplateCategory templateCategory;

    @Builder.Default
    @Column(name = "language_code", nullable = false, length = 8)
    private String languageCode = "en";

    @Column(name = "meta_message_id", length = 128)
    private String metaMessageId;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private WaMessageStatus status = WaMessageStatus.QUEUED;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Builder.Default
    @Column(name = "billed_cost_inr", nullable = false, precision = 8, scale = 4)
    private BigDecimal billedCostInr = UTILITY_COST_INCL_GST_INR;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (billedCostInr == null) {
            billedCostInr = UTILITY_COST_INCL_GST_INR;
        }
    }
}
