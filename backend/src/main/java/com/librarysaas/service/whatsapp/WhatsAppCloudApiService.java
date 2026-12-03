package com.librarysaas.service.whatsapp;

import com.librarysaas.config.AppWhatsAppProperties;
import com.librarysaas.domain.entity.Organization;
import com.librarysaas.domain.entity.Payment;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.domain.entity.WhatsappMessageLog;
import com.librarysaas.domain.enums.FeatureKey;
import com.librarysaas.domain.enums.WaMessageStatus;
import com.librarysaas.domain.enums.WaReceiptStatus;
import com.librarysaas.domain.enums.WaTemplateCategory;
import com.librarysaas.domain.service.PricingEntitlementService;
import com.librarysaas.domain.service.PricingEntitlementService.EntitlementContext;
import com.librarysaas.domain.service.PricingEntitlementService.EntitlementDecision;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.repository.OrganizationRepository;
import com.librarysaas.repository.PaymentRepository;
import com.librarysaas.repository.WhatsappMessageLogRepository;
import com.librarysaas.security.PrivateStorageService;
import com.librarysaas.security.TenantContextHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Meta WhatsApp Cloud API client strictly enforcing Utility-only templates ({@code en} and {@code hi}),
 * organization monthly quotas, per-student fair-usage caps, and signed webhook status tracking.
 */
@Slf4j
@Service
public class WhatsAppCloudApiService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private final AppWhatsAppProperties properties;
    private final PricingEntitlementService pricingEntitlementService;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final BranchMembershipRepository branchMembershipRepository;
    private final WhatsappMessageLogRepository messageLogRepository;
    private final PaymentRepository paymentRepository;
    private final PrivateStorageService privateStorageService;
    private final JdbcTemplate jdbcTemplate;
    private final RestClient restClient;

    public WhatsAppCloudApiService(
            AppWhatsAppProperties properties,
            PricingEntitlementService pricingEntitlementService,
            OrganizationRepository organizationRepository,
            BranchRepository branchRepository,
            BranchMembershipRepository branchMembershipRepository,
            WhatsappMessageLogRepository messageLogRepository,
            PaymentRepository paymentRepository,
            PrivateStorageService privateStorageService,
            JdbcTemplate jdbcTemplate,
            RestClient.Builder restClientBuilder
    ) {
        this.properties = properties;
        this.pricingEntitlementService = pricingEntitlementService;
        this.organizationRepository = organizationRepository;
        this.branchRepository = branchRepository;
        this.branchMembershipRepository = branchMembershipRepository;
        this.messageLogRepository = messageLogRepository;
        this.paymentRepository = paymentRepository;
        this.privateStorageService = privateStorageService;
        this.jdbcTemplate = jdbcTemplate;
        this.restClient = restClientBuilder.baseUrl(properties.getApiBaseUrl()).build();
    }

    public record DispatchResult(
            boolean dispatched,
            WaMessageStatus status,
            String metaMessageId,
            String reason
    ) {
    }

    @Transactional
    public DispatchResult sendFeeReceiptTemplate(
            Student student,
            Payment payment,
            String seatLabel,
            String shiftSummary,
            String languageCode
    ) {
        EntitlementDecision decision = checkEligibilityAndReserveQuota(
                student.getOrganizationId(), student.getId(), FeatureKey.WHATSAPP_RECEIPT);
        if (!decision.allowed()) {
            payment.setWaReceiptStatus(WaReceiptStatus.SKIPPED);
            paymentRepository.save(payment);
            return new DispatchResult(false, WaMessageStatus.FAILED, null, decision.message());
        }

        String pdfUrl = "";
        if (payment.getReceiptPdfKey() != null && !payment.getReceiptPdfKey().isBlank()) {
            try {
                pdfUrl = privateStorageService.generateDownloadUrl(
                        student.getOrganizationId(), student.getBranchId(), payment.getReceiptPdfKey()).url();
            } catch (Exception ex) {
                log.warn("Could not generate pre-signed URL for receipt PDF {}: {}",
                        payment.getReceiptPdfKey(), ex.getMessage());
            }
        }

        String lang = normalizeLanguage(languageCode);
        List<Map<String, Object>> components = new java.util.ArrayList<>();
        if (!pdfUrl.isBlank()) {
            components.add(Map.of(
                    "type", "header",
                    "parameters", List.of(Map.of(
                            "type", "document",
                            "document", Map.of(
                                    "link", pdfUrl,
                                    "filename", payment.getReceiptNumber() + ".pdf"
                            )
                    ))
            ));
        }
        components.add(Map.of(
                "type", "body",
                "parameters", List.of(
                        textParam(student.getName()),
                        textParam(payment.getReceiptNumber()),
                        textParam(payment.getAmountPaid().toPlainString()),
                        textParam(seatLabel != null ? seatLabel : "FLOATING"),
                        textParam(shiftSummary != null ? shiftSummary : "Flexible")
                )
        ));

        DispatchResult result = dispatchTemplateToMeta(
                student,
                WaTemplateCategory.UTILITY_RECEIPT,
                properties.getUtilityTemplateReceipt(),
                lang,
                components
        );

        payment.setWaReceiptStatus(result.dispatched() ? WaReceiptStatus.SENT : WaReceiptStatus.FAILED);
        paymentRepository.save(payment);
        return result;
    }

    @Transactional
    public DispatchResult sendPaymentDueNoticeTemplate(
            Student student,
            String dueAmountInr,
            LocalDate dueDate,
            String languageCode
    ) {
        EntitlementDecision decision = checkEligibilityAndReserveQuota(
                student.getOrganizationId(), student.getId(), FeatureKey.WHATSAPP_DUE);
        if (!decision.allowed()) {
            return new DispatchResult(false, WaMessageStatus.FAILED, null, decision.message());
        }

        String lang = normalizeLanguage(languageCode);
        List<Map<String, Object>> components = List.of(Map.of(
                "type", "body",
                "parameters", List.of(
                        textParam(student.getName()),
                        textParam(student.getMemberCode()),
                        textParam(dueAmountInr),
                        textParam(DATE_FMT.format(dueDate))
                )
        ));

        return dispatchTemplateToMeta(
                student,
                WaTemplateCategory.UTILITY_DUE,
                properties.getUtilityTemplateDue(),
                lang,
                components
        );
    }

    @Transactional
    public DispatchResult sendSeatExpiryReminderTemplate(
            Student student,
            String seatLabel,
            String shiftSummary,
            LocalDate expiryDate,
            String languageCode
    ) {
        EntitlementDecision decision = checkEligibilityAndReserveQuota(
                student.getOrganizationId(), student.getId(), FeatureKey.WHATSAPP_EXPIRY);
        if (!decision.allowed()) {
            return new DispatchResult(false, WaMessageStatus.FAILED, null, decision.message());
        }

        String lang = normalizeLanguage(languageCode);
        List<Map<String, Object>> components = List.of(Map.of(
                "type", "body",
                "parameters", List.of(
                        textParam(student.getName()),
                        textParam(seatLabel != null ? seatLabel : "FLOATING"),
                        textParam(shiftSummary != null ? shiftSummary : "Flexible"),
                        textParam(DATE_FMT.format(expiryDate))
                )
        ));

        return dispatchTemplateToMeta(
                student,
                WaTemplateCategory.UTILITY_EXPIRY,
                properties.getUtilityTemplateExpiry(),
                lang,
                components
        );
    }

    public boolean verifyMetaSignature(byte[] rawPayload, String signatureHeader) {
        String appSecret = properties.getAppSecret();
        if (appSecret == null || appSecret.isBlank() || signatureHeader == null
                || !signatureHeader.startsWith("sha256=")) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expectedBytes = mac.doFinal(rawPayload);
            StringBuilder hex = new StringBuilder(expectedBytes.length * 2);
            for (byte b : expectedBytes) {
                hex.append(String.format("%02x", b));
            }
            String expectedHeader = "sha256=" + hex;
            return MessageDigest.isEqual(
                    expectedHeader.getBytes(StandardCharsets.UTF_8),
                    signatureHeader.getBytes(StandardCharsets.UTF_8)
            );
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("Failed to verify Meta X-Hub-Signature-256", ex);
        }
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public void processWebhookPayload(Map<String, Object> payload) {
        if (payload == null || !(payload.get("entry") instanceof List<?> entries)) {
            return;
        }
        TenantContextHolder.runBypassingRls(() -> {
            for (Object entryObj : entries) {
                if (!(entryObj instanceof Map<?, ?> entry) || !(entry.get("changes") instanceof List<?> changes)) {
                    continue;
                }
                for (Object changeObj : changes) {
                    if (!(changeObj instanceof Map<?, ?> change)
                            || !(change.get("value") instanceof Map<?, ?> value)
                            || !(value.get("statuses") instanceof List<?> statuses)) {
                        continue;
                    }
                    for (Object statusObj : statuses) {
                        if (!(statusObj instanceof Map<?, ?> statusMap)) {
                            continue;
                        }
                        String metaId = statusMap.get("id") != null ? statusMap.get("id").toString() : null;
                        String rawStatus = statusMap.get("status") != null ? statusMap.get("status").toString() : null;
                        if (metaId == null || rawStatus == null) {
                            continue;
                        }
                        messageLogRepository.findByMetaMessageId(metaId).ifPresent(msgLog -> {
                            WaMessageStatus mapped = switch (rawStatus.toLowerCase()) {
                                case "sent" -> WaMessageStatus.SENT;
                                case "delivered" -> WaMessageStatus.DELIVERED;
                                case "read" -> WaMessageStatus.READ;
                                case "failed" -> WaMessageStatus.FAILED;
                                default -> msgLog.getStatus();
                            };
                            msgLog.setStatus(mapped);
                            if (mapped == WaMessageStatus.FAILED && statusMap.get("errors") instanceof List<?> errs
                                    && !errs.isEmpty() && errs.getFirst() instanceof Map<?, ?> firstErr
                                    && firstErr.get("code") != null) {
                                msgLog.setErrorCode(firstErr.get("code").toString());
                            }
                            messageLogRepository.save(msgLog);
                        });
                    }
                }
            }
            return null;
        });
    }

    private EntitlementDecision checkEligibilityAndReserveQuota(
            UUID organizationId,
            UUID studentId,
            FeatureKey featureKey
    ) {
        Organization org = TenantContextHolder.runBypassingRls(() ->
                organizationRepository.findById(organizationId).orElse(null));
        if (org == null) {
            return EntitlementDecision.deny(
                    com.librarysaas.domain.enums.PlanTier.BASIC, false, false,
                    PricingEntitlementService.DenialReason.SUBSCRIPTION_INACTIVE,
                    "Organization not found");
        }

        int activeBranches = TenantContextHolder.runBypassingRls(() ->
                branchRepository.countByOrganizationIdAndActiveTrue(organizationId));
        int activeStaff = TenantContextHolder.runBypassingRls(() ->
                branchMembershipRepository.countByOrganizationIdAndActiveTrue(organizationId));

        Instant monthStart = LocalDate.now(IST).withDayOfMonth(1).atStartOfDay(IST).toInstant();
        int studentMonthlySent = (int) messageLogRepository
                .countByOrganizationIdAndStudentIdAndCreatedAtGreaterThanEqual(
                        organizationId, studentId, monthStart);

        EntitlementContext ctx = EntitlementContext.fromOrganization(org, activeBranches, activeStaff);
        EntitlementDecision decision = pricingEntitlementService.checkFeatureEntitlement(
                ctx, featureKey, studentMonthlySent, Instant.now());
        if (!decision.allowed()) {
            return decision;
        }

        int updated = jdbcTemplate.update(
                "UPDATE organizations SET wa_monthly_used = wa_monthly_used + 1, updated_at = NOW() "
                        + "WHERE id = ? AND wa_monthly_used < wa_monthly_quota",
                organizationId);
        if (updated == 0) {
            return EntitlementDecision.deny(
                    decision.effectiveTier(),
                    decision.trialActive(),
                    false,
                    PricingEntitlementService.DenialReason.ORG_WA_QUOTA_EXCEEDED,
                    "Monthly WhatsApp quota exhausted"
            );
        }
        return decision;
    }

    private DispatchResult dispatchTemplateToMeta(
            Student student,
            WaTemplateCategory category,
            String templateName,
            String languageCode,
            List<Map<String, Object>> components
    ) {
        String recipient = student.getWhatsappPhone() != null && !student.getWhatsappPhone().isBlank()
                ? student.getWhatsappPhone()
                : student.getPhone();
        String normalizedRecipient = recipient.startsWith("+") ? recipient.substring(1) : "91" + recipient.replaceAll("\\D", "");

        WhatsappMessageLog logEntry = WhatsappMessageLog.builder()
                .studentId(student.getId())
                .templateCategory(category)
                .languageCode(languageCode)
                .status(WaMessageStatus.QUEUED)
                .billedCostInr(properties.getUtilityRateInclGstInr())
                .build();
        logEntry.setOrganizationId(student.getOrganizationId());
        logEntry.setBranchId(student.getBranchId());

        if (properties.getPhoneNumberId() == null || properties.getPhoneNumberId().isBlank()
                || properties.getAccessToken() == null || properties.getAccessToken().isBlank()) {
            String simulatedId = "wamid.dev." + UUID.randomUUID();
            logEntry.setMetaMessageId(simulatedId);
            logEntry.setStatus(WaMessageStatus.SENT);
            messageLogRepository.save(logEntry);
            return new DispatchResult(true, WaMessageStatus.SENT, simulatedId, "Dispatched in dev simulation mode");
        }

        Map<String, Object> body = Map.of(
                "messaging_product", "whatsapp",
                "recipient_type", "individual",
                "to", normalizedRecipient,
                "type", "template",
                "template", Map.of(
                        "name", templateName,
                        "language", Map.of("code", languageCode),
                        "components", components
                )
        );

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> response = restClient.post()
                    .uri("/{phoneNumberId}/messages", properties.getPhoneNumberId())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getAccessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            String metaId = null;
            if (response != null && response.get("messages") instanceof List<?> msgs
                    && !msgs.isEmpty() && msgs.getFirst() instanceof Map<?, ?> firstMsg
                    && firstMsg.get("id") != null) {
                metaId = firstMsg.get("id").toString();
            }
            logEntry.setMetaMessageId(metaId);
            logEntry.setStatus(WaMessageStatus.SENT);
            messageLogRepository.save(logEntry);
            return new DispatchResult(true, WaMessageStatus.SENT, metaId, "Sent");
        } catch (Exception ex) {
            log.error("Meta WhatsApp dispatch failed for student {}: {}", student.getId(), ex.getMessage());
            logEntry.setStatus(WaMessageStatus.FAILED);
            logEntry.setErrorCode("META_API_ERROR");
            messageLogRepository.save(logEntry);
            return new DispatchResult(false, WaMessageStatus.FAILED, null, ex.getMessage());
        }
    }

    private String normalizeLanguage(String code) {
        if ("hi".equalsIgnoreCase(code)) {
            return "hi";
        }
        return "en";
    }

    private Map<String, Object> textParam(String value) {
        return Map.of("type", "text", "text", value != null ? value : "-");
    }
}
