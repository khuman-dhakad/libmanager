package com.librarysaas.security;

import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.security.exception.InvalidOtpException;
import com.librarysaas.security.exception.OtpMaxAttemptsExceededException;
import com.librarysaas.security.exception.RateLimitExceededException;
import com.librarysaas.security.otp.SmsOtpProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Map;

/**
 * Redis-backed mobile OTP authentication engine.
 * Enforces max 3 OTP requests per 10 minutes per phone AND per IP,
 * plus max 5 verification attempts per issued OTP challenge.
 */
@Service
@RequiredArgsConstructor
public class OtpAuthService {

    private static final String OTP_CHALLENGE_PREFIX = "otp:challenge:";
    private static final String OTP_RL_PHONE_PREFIX = "otp:rl:phone:";
    private static final String OTP_RL_IP_PREFIX = "otp:rl:ip:";

    private final AppSecurityProperties properties;
    private final StringRedisTemplate redisTemplate;
    private final SmsOtpProvider smsOtpProvider;
    private final OwnerOnboardingService ownerOnboardingService;
    private final JwtTokenService jwtTokenService;
    private final SecureRandom secureRandom = new SecureRandom();

    public record SendOtpResult(
            String normalizedPhone,
            long expiresInSeconds
    ) {
    }

    public record AuthSessionResult(
            TenantPrincipal principal,
            JwtTokenService.TokenPair tokens
    ) {
    }

    public SendOtpResult sendOtp(String rawPhone, String clientIp) {
        String normalizedPhone = PhoneNumberNormalizer.normalizeIndianMobile(rawPhone);
        String effectiveIp = (clientIp != null && !clientIp.isBlank()) ? clientIp : "unknown";

        AppSecurityProperties.Otp otpCfg = properties.getOtp();
        Duration window = Duration.ofSeconds(otpCfg.getRateLimitWindowSeconds());
        enforceOtpRateLimit(OTP_RL_PHONE_PREFIX + normalizedPhone, otpCfg.getMaxRequestsPerWindow(), window);
        enforceOtpRateLimit(OTP_RL_IP_PREFIX + effectiveIp, otpCfg.getMaxRequestsPerWindow(), window);

        String otpCode = generateNumericOtp(otpCfg.getLength());
        String challengeKey = OTP_CHALLENGE_PREFIX + normalizedPhone;
        Duration ttl = Duration.ofSeconds(otpCfg.getTtlSeconds());

        HashOperations<String, String, String> hashOps = redisTemplate.opsForHash();
        hashOps.putAll(challengeKey, Map.of(
                "hash", hashOtp(normalizedPhone, otpCode),
                "attempts", "0"
        ));
        redisTemplate.expire(challengeKey, ttl);

        smsOtpProvider.sendOtp(normalizedPhone, otpCode, ttl);
        return new SendOtpResult(normalizedPhone, otpCfg.getTtlSeconds());
    }

    public AuthSessionResult verifyOtp(
            String rawPhone,
            String otpCode,
            String ownerName,
            String libraryName,
            String clientIp
    ) {
        String normalizedPhone = PhoneNumberNormalizer.normalizeIndianMobile(rawPhone);
        if (otpCode == null || !otpCode.matches("^\\d{" + properties.getOtp().getLength() + "}$")) {
            throw new InvalidOtpException("Invalid OTP format");
        }

        String challengeKey = OTP_CHALLENGE_PREFIX + normalizedPhone;
        HashOperations<String, String, String> hashOps = redisTemplate.opsForHash();
        String expectedHash = hashOps.get(challengeKey, "hash");
        if (expectedHash == null) {
            throw new InvalidOtpException("OTP expired or not requested");
        }

        int maxAttempts = properties.getOtp().getMaxVerifyAttempts();
        Long attemptNum = hashOps.increment(challengeKey, "attempts", 1L);
        long currentAttempts = attemptNum != null ? attemptNum : 1L;
        if (currentAttempts > maxAttempts) {
            redisTemplate.delete(challengeKey);
            throw new OtpMaxAttemptsExceededException(
                    "Maximum OTP verification attempts exceeded. Please request a new OTP.");
        }

        String actualHash = hashOtp(normalizedPhone, otpCode);
        boolean matched = MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                actualHash.getBytes(StandardCharsets.UTF_8)
        );

        if (!matched) {
            if (currentAttempts >= maxAttempts) {
                redisTemplate.delete(challengeKey);
                throw new OtpMaxAttemptsExceededException(
                        "Maximum OTP verification attempts exceeded. Please request a new OTP.");
            }
            throw new InvalidOtpException("Incorrect OTP code");
        }

        redisTemplate.delete(challengeKey);

        TenantPrincipal principal = ownerOnboardingService.findOrProvisionOwnerPrincipal(
                normalizedPhone, ownerName, libraryName, clientIp);
        JwtTokenService.TokenPair tokens = jwtTokenService.issueNewSession(principal);
        return new AuthSessionResult(principal, tokens);
    }

    private void enforceOtpRateLimit(String key, int maxRequests, Duration window) {
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, window);
        }
        if (count != null && count > maxRequests) {
            Long ttlSeconds = redisTemplate.getExpire(key);
            long retryAfter = (ttlSeconds != null && ttlSeconds > 0) ? ttlSeconds : window.toSeconds();
            throw new RateLimitExceededException(
                    "Too many OTP requests. Please wait before requesting another OTP.",
                    retryAfter
            );
        }
    }

    private String generateNumericOtp(int length) {
        AppSecurityProperties.Otp otpCfg = properties.getOtp();
        if ("mock".equalsIgnoreCase(otpCfg.getProvider())
                && otpCfg.getMockFixedCode() != null
                && otpCfg.getMockFixedCode().matches("^\\d{" + length + "}$")) {
            return otpCfg.getMockFixedCode();
        }
        int bound = (int) Math.pow(10, length);
        int value = secureRandom.nextInt(bound);
        return String.format("%0" + length + "d", value);
    }

    private static String hashOtp(String normalizedPhone, String otpCode) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((normalizedPhone + ":" + otpCode).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
