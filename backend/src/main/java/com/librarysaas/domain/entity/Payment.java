package com.librarysaas.domain.entity;

import com.librarysaas.domain.enums.PaymentMode;
import com.librarysaas.domain.enums.TransactionType;
import com.librarysaas.domain.enums.WaReceiptStatus;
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
@Table(name = "payments")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Payment extends BranchScopedEntity {

    @Id
    @GeneratedValue
    @UuidV7
    private UUID id;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", insertable = false, updatable = false)
    private Student student;

    @Column(name = "allocation_id")
    private UUID allocationId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "allocation_id", insertable = false, updatable = false)
    private SeatAllocation allocation;

    @Column(name = "receipt_number", nullable = false, length = 64)
    private String receiptNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 24)
    private TransactionType transactionType;

    @Column(name = "total_fee", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalFee;

    @Column(name = "amount_paid", nullable = false, precision = 10, scale = 2)
    private BigDecimal amountPaid;

    @Column(name = "fee_due", nullable = false, precision = 10, scale = 2)
    private BigDecimal feeDue;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 24)
    private PaymentMode paymentMode;

    @Column(name = "received_by_user_id", nullable = false)
    private UUID receivedByUserId;

    @Column(name = "payment_date", nullable = false)
    private Instant paymentDate;

    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;

    @Column(name = "receipt_pdf_key", columnDefinition = "TEXT")
    private String receiptPdfKey;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "wa_receipt_status", nullable = false, length = 24)
    private WaReceiptStatus waReceiptStatus = WaReceiptStatus.SKIPPED;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (paymentDate == null) {
            paymentDate = now;
        }
        if (createdAt == null) {
            createdAt = now;
        }
    }
}
