package com.librarysaas.service.receipt;

import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.Payment;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.enums.Gender;
import com.librarysaas.domain.enums.PaymentMode;
import com.librarysaas.domain.enums.TransactionType;
import com.librarysaas.security.PrivateStorageService;
import com.librarysaas.service.receipt.PdfReceiptService.DailyActivityItem;
import com.librarysaas.service.receipt.PdfReceiptService.DailyReportPdfData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class PdfReceiptServiceTest {

    @Mock
    private PrivateStorageService storageService;

    @Test
    void shouldGenerateValidOpenPdfFeeReceiptAndDailyActionReport() {
        PdfReceiptService service = new PdfReceiptService(storageService);

        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        Branch branch = Branch.builder()
                .id(branchId)
                .name("Saraswati Study Library")
                .address("24 MG Road, Civil Lines")
                .city("Prayagraj")
                .state("Uttar Pradesh")
                .pincode("211001")
                .contactPhone("+919876543210")
                .email("desk@saraswatilib.in")
                .termsAndConditions(List.of("Maintain pin-drop silence.", "Carry student ID card daily."))
                .build();
        branch.setOrganizationId(orgId);

        Student student = Student.builder()
                .id(UUID.randomUUID())
                .memberCode("HL-0042")
                .name("Ananya Mishra")
                .phone("+919811122233")
                .gender(Gender.FEMALE)
                .build();

        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .receiptNumber("REC-20261126-A1B2C3")
                .transactionType(TransactionType.NEW_ADMISSION)
                .totalFee(new BigDecimal("1200.00"))
                .amountPaid(new BigDecimal("1000.00"))
                .feeDue(new BigDecimal("200.00"))
                .paymentMode(PaymentMode.UPI)
                .paymentDate(Instant.parse("2026-11-26T04:30:00Z"))
                .remarks("First installment")
                .build();

        byte[] receiptPdf = service.renderFeeReceiptPdf(
                branch, student, payment, "S-12", "Morning (06:00-14:00)",
                LocalDate.of(2026, 11, 26), LocalDate.of(2026, 12, 25));

        assertThat(receiptPdf).hasSizeGreaterThan(1000);
        assertThat(new String(receiptPdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

        byte[] reportPdf = service.renderDailyActionReportPdf(new DailyReportPdfData(
                branch,
                LocalDate.of(2026, 11, 26),
                new BigDecimal("14500.00"),
                new BigDecimal("1500.00"),
                8,
                5,
                2,
                List.of(new DailyActivityItem("10:00 AM", "STUDENT_FIXED_ADMISSION", "STUDENT (HL-0042)"))
        ));

        assertThat(reportPdf).hasSizeGreaterThan(1000);
        assertThat(new String(reportPdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }
}
