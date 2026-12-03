package com.librarysaas.security.otp;

import java.time.Duration;

/**
 * Pluggable SMS OTP transport abstraction for Indian DLT-compliant OTP delivery.
 */
public interface SmsOtpProvider {
    void sendOtp(String normalizedPhoneE164, String otpCode, Duration ttl);
}
