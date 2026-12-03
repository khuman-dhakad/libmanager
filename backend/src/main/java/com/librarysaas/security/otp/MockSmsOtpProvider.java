package com.librarysaas.security.otp;

import com.librarysaas.security.PhoneNumberNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Development/test console SMS OTP provider. Active only when {@code app.security.otp.provider=mock}.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.security.otp.provider", havingValue = "mock", matchIfMissing = true)
public class MockSmsOtpProvider implements SmsOtpProvider {

    @Override
    public void sendOtp(String normalizedPhoneE164, String otpCode, Duration ttl) {
        log.info("[MOCK-SMS-OTP] Dispatched OTP {} to {} (valid for {}s)",
                otpCode, PhoneNumberNormalizer.maskPhone(normalizedPhoneE164), ttl.toSeconds());
    }
}
