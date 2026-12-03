package com.librarysaas.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.librarysaas.config.AppWhatsAppProperties;
import com.librarysaas.service.SettingsService;
import com.librarysaas.service.whatsapp.WhatsAppCloudApiService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final WhatsAppCloudApiService whatsAppCloudApiService;
    private final SettingsService settingsService;
    private final AppWhatsAppProperties whatsAppProperties;
    private final ObjectMapper objectMapper;

    @GetMapping("/whatsapp")
    public ResponseEntity<String> verifyWhatsAppChallenge(
            @RequestParam("hub.mode") String mode,
            @RequestParam("hub.verify_token") String verifyToken,
            @RequestParam("hub.challenge") String challenge
    ) {
        if ("subscribe".equals(mode) && verifyToken.equals(whatsAppProperties.getWebhookVerifyToken())) {
            return ResponseEntity.ok(challenge);
        }
        throw new AccessDeniedException("Invalid Meta webhook verification token");
    }

    @PostMapping("/whatsapp")
    @SuppressWarnings("unchecked")
    public ResponseEntity<Map<String, String>> receiveWhatsAppStatus(
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody byte[] rawBody
    ) throws IOException {
        if (!whatsAppCloudApiService.verifyMetaSignature(rawBody, signature)) {
            throw new AccessDeniedException("Invalid Meta X-Hub-Signature-256");
        }
        Map<String, Object> payload = objectMapper.readValue(rawBody, Map.class);
        whatsAppCloudApiService.processWebhookPayload(payload);
        return ResponseEntity.ok(Map.of("status", "ok"));
    }

    @PostMapping("/razorpay")
    @SuppressWarnings("unchecked")
    public ResponseEntity<Map<String, String>> receiveRazorpayWebhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestBody byte[] rawBody
    ) throws IOException {
        if (!settingsService.verifyRazorpaySignature(rawBody, signature)) {
            throw new AccessDeniedException("Invalid Razorpay webhook signature");
        }
        Map<String, Object> payload = objectMapper.readValue(rawBody, Map.class);
        Object event = payload.get("event");
        if (("payment.captured".equals(event) || "order.paid".equals(event))
                && payload.get("payload") instanceof Map<?, ?> outerPayload
                && outerPayload.get("payment") instanceof Map<?, ?> paymentWrap
                && paymentWrap.get("entity") instanceof Map<?, ?> entity) {
            String orderId = entity.get("order_id") != null ? entity.get("order_id").toString() : null;
            String paymentId = entity.get("id") != null ? entity.get("id").toString() : null;
            if (orderId != null && paymentId != null) {
                settingsService.handleRazorpayPaymentCaptured(orderId, paymentId);
            }
        }
        return ResponseEntity.ok(Map.of("status", "ok"));
    }
}
