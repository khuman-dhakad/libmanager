package com.librarysaas.security.otp;

import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.security.PhoneNumberNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

/**
 * Production MSG91 DLT-compliant OTP provider using MSG91 v5 API.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.security.otp.provider", havingValue = "msg91")
public class Msg91SmsOtpProvider implements SmsOtpProvider {

    private final AppSecurityProperties properties;
    private final RestClient restClient;

    public Msg91SmsOtpProvider(AppSecurityProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder
                .baseUrl(properties.getOtp().getMsg91BaseUrl())
                .build();
    }

    @Override
    public void sendOtp(String normalizedPhoneE164, String otpCode, Duration ttl) {
        AppSecurityProperties.Otp otpCfg = properties.getOtp();
        if (otpCfg.getMsg91AuthKey() == null || otpCfg.getMsg91AuthKey().isBlank()
                || otpCfg.getMsg91TemplateId() == null || otpCfg.getMsg91TemplateId().isBlank()) {
            throw new IllegalStateException("MSG91 authKey and templateId must be configured when provider=msg91");
        }

        String mobileNoPlus = normalizedPhoneE164.startsWith("+")
                ? normalizedPhoneE164.substring(1)
                : normalizedPhoneE164;

        Map<String, Object> payload = Map.of(
                "template_id", otpCfg.getMsg91TemplateId(),
                "mobile", mobileNoPlus,
                "otp", otpCode,
                "otp_expiry", Math.max(1L, ttl.toMinutes())
        );

        restClient.post()
                .uri("/otp")
                .header("authkey", otpCfg.getMsg91AuthKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();

        log.info("MSG91 DLT OTP dispatched to {}", PhoneNumberNormalizer.maskPhone(normalizedPhoneE164));
    }
}
