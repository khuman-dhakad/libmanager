package com.librarysaas.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;
import com.librarysaas.security.exception.InvalidOtpException;
import com.librarysaas.security.exception.InvalidTokenException;
import com.librarysaas.security.exception.OtpMaxAttemptsExceededException;
import com.librarysaas.security.exception.RateLimitExceededException;
import com.librarysaas.security.otp.SmsOtpProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OtpAuthAndJwtUnitTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private HashOperations<String, Object, Object> hashOps;
    @Mock
    private SetOperations<String, String> setOps;
    @Mock
    private SmsOtpProvider smsOtpProvider;
    @Mock
    private OwnerOnboardingService ownerOnboardingService;

    private AppSecurityProperties properties;
    private JwtTokenService jwtTokenService;
    private OtpAuthService otpAuthService;

    private final Map<String, String> kvStore = new ConcurrentHashMap<>();
    private final Map<String, Map<String, String>> hashStore = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> setStore = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> counters = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        properties = new AppSecurityProperties();
        properties.getJwt().setSecret("unit-test-jwt-secret-key-at-least-64-characters-long-2026-libmanager");
        properties.getJwt().setAccessTokenTtlSeconds(900);
        properties.getJwt().setRefreshTokenTtlSeconds(2592000);

        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOps);
        lenient().when(redisTemplate.opsForHash()).thenReturn(hashOps);
        lenient().when(redisTemplate.opsForSet()).thenReturn(setOps);

        lenient().when(valueOps.increment(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            return counters.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
        });
        lenient().doAnswer(inv -> {
            kvStore.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOps).set(anyString(), anyString(), any(Duration.class));
        lenient().when(valueOps.get(anyString())).thenAnswer(inv -> kvStore.get(inv.<String>getArgument(0)));
        lenient().when(redisTemplate.hasKey(anyString())).thenAnswer(inv -> kvStore.containsKey(inv.<String>getArgument(0)));
        lenient().when(redisTemplate.getExpire(anyString())).thenReturn(300L);
        lenient().when(redisTemplate.delete(anyString())).thenAnswer(inv -> {
            String k = inv.getArgument(0);
            boolean removed = kvStore.remove(k) != null || hashStore.remove(k) != null || setStore.remove(k) != null;
            return removed;
        });

        lenient().doAnswer(inv -> {
            String k = inv.getArgument(0);
            Map<String, String> map = inv.getArgument(1);
            hashStore.computeIfAbsent(k, ignored -> new HashMap<>()).putAll(map);
            return null;
        }).when(hashOps).putAll(anyString(), anyMap());
        lenient().when(hashOps.get(anyString(), any())).thenAnswer(inv -> {
            Map<String, String> m = hashStore.get(inv.<String>getArgument(0));
            return m == null ? null : m.get(inv.getArgument(1));
        });
        lenient().when(hashOps.increment(anyString(), any(), anyLong())).thenAnswer(inv -> {
            String k = inv.getArgument(0);
            String f = inv.getArgument(1);
            long delta = inv.getArgument(2);
            Map<String, String> m = hashStore.computeIfAbsent(k, ignored -> new HashMap<>());
            long next = Long.parseLong(m.getOrDefault(f, "0")) + delta;
            m.put(f, Long.toString(next));
            return next;
        });

        lenient().when(setOps.add(anyString(), anyString())).thenAnswer(inv -> {
            setStore.computeIfAbsent(inv.getArgument(0), ignored -> new HashSet<>()).add(inv.getArgument(1));
            return 1L;
        });
        lenient().when(setOps.members(anyString())).thenAnswer(inv ->
                setStore.getOrDefault(inv.<String>getArgument(0), Set.of()));

        jwtTokenService = new JwtTokenService(properties, redisTemplate, new ObjectMapper());
        jwtTokenService.initKey();
        otpAuthService = new OtpAuthService(
                properties, redisTemplate, smsOtpProvider, ownerOnboardingService, jwtTokenService);
    }

    @Test
    void shouldNormalizeIndianPhoneNumbers() {
        assertThat(PhoneNumberNormalizer.normalizeIndianMobile("9876543210")).isEqualTo("+919876543210");
        assertThat(PhoneNumberNormalizer.normalizeIndianMobile("+91 98765-43210")).isEqualTo("+919876543210");
        assertThat(PhoneNumberNormalizer.normalizeIndianMobile("09876543210")).isEqualTo("+919876543210");
        assertThatThrownBy(() -> PhoneNumberNormalizer.normalizeIndianMobile("1234567890"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldEnforceOtpRequestRateLimitAndMaxFiveVerifyAttempts() {
        otpAuthService.sendOtp("9876543210", "10.0.0.1");
        otpAuthService.sendOtp("9876543210", "10.0.0.1");
        otpAuthService.sendOtp("9876543210", "10.0.0.1");

        // 4th OTP request in 10 minutes must fail with 429 rate-limit exception
        assertThatThrownBy(() -> otpAuthService.sendOtp("9876543210", "10.0.0.2"))
                .isInstanceOf(RateLimitExceededException.class);

        // Capture issued OTP
        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(smsOtpProvider, org.mockito.Mockito.times(3)).sendOtp(anyString(), otpCaptor.capture(), any());
        String latestOtp = otpCaptor.getValue();
        String wrongOtp = latestOtp.equals("000000") ? "111111" : "000000";

        // 4 wrong attempts -> InvalidOtpException
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> otpAuthService.verifyOtp("9876543210", wrongOtp, null, null, "10.0.0.1"))
                    .isInstanceOf(InvalidOtpException.class);
        }
        // 5th wrong attempt -> OtpMaxAttemptsExceededException + invalidates challenge
        assertThatThrownBy(() -> otpAuthService.verifyOtp("9876543210", wrongOtp, null, null, "10.0.0.1"))
                .isInstanceOf(OtpMaxAttemptsExceededException.class);

        // Even correct OTP cannot succeed after lockout
        assertThatThrownBy(() -> otpAuthService.verifyOtp("9876543210", latestOtp, null, null, "10.0.0.1"))
                .isInstanceOf(InvalidOtpException.class);
    }

    @Test
    void shouldIssueRotateDetectReplayAndRevokeJwtTokens() {
        TenantPrincipal principal = new TenantPrincipal(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                MembershipRole.ORG_OWNER,
                Set.of(PermissionKey.STUDENT_CREATE, PermissionKey.STUDENT_DELETE),
                false,
                false,
                "127.0.0.1"
        );
        when(ownerOnboardingService.findOrProvisionOwnerPrincipal("+919876500000", "Rahul", "Apex", "127.0.0.1"))
                .thenReturn(principal);

        otpAuthService.sendOtp("9876500000", "127.0.0.1");
        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(smsOtpProvider).sendOtp(anyString(), otpCaptor.capture(), any());

        OtpAuthService.AuthSessionResult session = otpAuthService.verifyOtp(
                "9876500000", otpCaptor.getValue(), "Rahul", "Apex", "127.0.0.1");

        JwtTokenService.AccessTokenClaims parsed = jwtTokenService.parseAndValidateAccessToken(
                session.tokens().accessToken());
        assertThat(parsed.organizationId()).isEqualTo(principal.organizationId());
        assertThat(parsed.role()).isEqualTo(MembershipRole.ORG_OWNER);

        // Rotate refresh token once
        JwtTokenService.TokenPair rotated = jwtTokenService.rotateRefreshToken(
                session.tokens().refreshToken(), "127.0.0.1");

        // Replaying already-used refresh token revokes the entire session family
        assertThatThrownBy(() -> jwtTokenService.rotateRefreshToken(
                session.tokens().refreshToken(), "127.0.0.1"))
                .isInstanceOf(InvalidTokenException.class);
        assertThatThrownBy(() -> jwtTokenService.rotateRefreshToken(
                rotated.refreshToken(), "127.0.0.1"))
                .isInstanceOf(InvalidTokenException.class);

        // Logout blacklists access token jti immediately
        jwtTokenService.revokeSession(rotated.refreshToken(), rotated.accessToken());
        assertThatThrownBy(() -> jwtTokenService.parseAndValidateAccessToken(rotated.accessToken()))
                .isInstanceOf(InvalidTokenException.class);
    }
}
