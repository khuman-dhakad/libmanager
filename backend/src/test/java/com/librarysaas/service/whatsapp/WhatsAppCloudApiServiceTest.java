package com.librarysaas.service.whatsapp;

import com.librarysaas.config.AppWhatsAppProperties;
import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.entity.Payment;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.entity.WhatsappMessageLog;
import com.librarysaas.domain.enums.PaymentMode;
import com.librarysaas.domain.enums.PlanTier;
import com.librarysaas.domain.enums.SeatBracket;
import com.librarysaas.domain.enums.SubscriptionStatus;
import com.librarysaas.domain.enums.TransactionType;
import com.librarysaas.domain.enums.WaMessageStatus;
import com.librarysaas.domain.enums.WaReceiptStatus;
import com.librarysaas.domain.service.PricingEntitlementService;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.OrganizationRepository;
import com.librarysaas.repository.PaymentRepository;
import com.librarysaas.repository.WhatsappMessageLogRepository;
import com.librarysaas.security.PrivateStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WhatsAppCloudApiServiceTest {

    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private BranchRepository branchRepository;
    @Mock
    private BranchMembershipRepository branchMembershipRepository;
    @Mock
    private WhatsappMessageLogRepository messageLogRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private PrivateStorageService privateStorageService;
    @Mock
    private JdbcTemplate jdbcTemplate;

    private AppWhatsAppProperties properties;
    private WhatsAppCloudApiService service;

    @BeforeEach
    void setUp() {
        properties = new AppWhatsAppProperties();
        properties.setAppSecret("meta-webhook-secret-key-2026");
        service = new WhatsAppCloudApiService(
                properties,
                new PricingEntitlementService(),
                organizationRepository,
                branchRepository,
                branchMembershipRepository,
                messageLogRepository,
                paymentRepository,
                privateStorageService,
                jdbcTemplate,
                RestClient.builder()
        );
    }

    @Test
    void shouldVerifyMetaHmacSignatureAndProcessStatusWebhooks() throws Exception {
        byte[] payload = "{\"entry\":[{\"changes\":[{\"value\":{\"statuses\":[{\"id\":\"wamid.123\",\"status\":\"delivered\"}]}}]}]}"
                .getBytes(StandardCharsets.UTF_8);

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(properties.getAppSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sigHeader = "sha256=" + HexFormat.of().formatHex(mac.doFinal(payload));

        assertThat(service.verifyMetaSignature(payload, sigHeader)).isTrue();
        assertThat(service.verifyMetaSignature(payload, "sha256=0000")).isFalse();
        assertThat(service.verifyMetaSignature(payload, null)).isFalse();

        WhatsappMessageLog logEntry = WhatsappMessageLog.builder()
                .metaMessageId("wamid.123")
                .status(WaMessageStatus.SENT)
                .build();
        when(messageLogRepository.findByMetaMessageId("wamid.123")).thenReturn(Optional.of(logEntry));

        service.processWebhookPayload(Map.of(
                "entry", List.of(Map.of(
                        "changes", List.of(Map.of(
                                "value", Map.of(
                                        "statuses", List.of(Map.of("id", "wamid.123", "status", "delivered"))
                                )
                        ))
                ))
        ));

        assertThat(logEntry.getStatus()).isEqualTo(WaMessageStatus.DELIVERED);
        verify(messageLogRepository).save(logEntry);
    }

    @Test
    void shouldRespectQuotaAndFairUsageCapsWhenDispatchingReceiptTemplate() {
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        Organization org = Organization.builder()
                .id(orgId)
                .name("Test Lib")
                .ownerUserId(UUID.randomUUID())
                .planTier(PlanTier.MINI)
                .seatBracket(SeatBracket.SEATS_1_50)
                .subscriptionStatus(SubscriptionStatus.ACTIVE)
                .currentPeriodEnd(Instant.now().plus(20, ChronoUnit.DAYS))
                .waMonthlyQuota(200)
                .waMonthlyUsed(10)
                .build();

        Student student = Student.builder()
                .id(studentId)
                .memberCode("HL-0001")
                .name("Rohit Verma")
                .phone("+919876543210")
                .build();
        student.setOrganizationId(orgId);
        student.setBranchId(branchId);

        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .studentId(studentId)
                .receiptNumber("REC-101")
                .transactionType(TransactionType.NEW_ADMISSION)
                .totalFee(new BigDecimal("1000.00"))
                .amountPaid(new BigDecimal("1000.00"))
                .feeDue(BigDecimal.ZERO)
                .paymentMode(PaymentMode.UPI)
                .paymentDate(Instant.now())
                .build();

        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(branchRepository.countByOrganizationIdAndActiveTrue(orgId)).thenReturn(1);
        when(branchMembershipRepository.countByOrganizationIdAndActiveTrue(orgId)).thenReturn(1);
        when(messageLogRepository.countByOrganizationIdAndStudentIdAndCreatedAtGreaterThanEqual(
                eq(orgId), eq(studentId), any())).thenReturn(0L);
        when(jdbcTemplate.update(anyString(), eq(orgId))).thenReturn(1);
        when(messageLogRepository.save(any(WhatsappMessageLog.class))).thenAnswer(inv -> inv.getArgument(0));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        WhatsAppCloudApiService.DispatchResult res = service.sendFeeReceiptTemplate(
                student, payment, "S-1", "Morning", "hi");

        assertThat(res.dispatched()).isTrue();
        assertThat(res.status()).isEqualTo(WaMessageStatus.SENT);
        assertThat(payment.getWaReceiptStatus()).isEqualTo(WaReceiptStatus.SENT);
    }
}
