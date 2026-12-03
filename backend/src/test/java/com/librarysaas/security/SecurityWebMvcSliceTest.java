package com.librarysaas.security;

import com.librarysaas.config.AppRazorpayProperties;
import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.config.AppWhatsAppProperties;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.security.ratelimit.ApiRateLimitFilter;
import com.librarysaas.security.ratelimit.RateLimitService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuthController.class)
@Import({SecurityConfig.class, AppSecurityProperties.class, AppWhatsAppProperties.class,
        AppRazorpayProperties.class, ApiRateLimitFilter.class,
        JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class SecurityWebMvcSliceTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OtpAuthService otpAuthService;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private RateLimitService rateLimitService;

    @MockitoBean
    private BranchRepository branchRepository;

    @MockitoBean
    private BranchMembershipRepository branchMembershipRepository;

    @Test
    void shouldReturnSecurityHeadersCookiesAndRfc7807ErrorsAcrossAuthEndpoints() throws Exception {
        when(rateLimitService.tryConsume(anyString(), anyInt(), any()))
                .thenReturn(new RateLimitService.RateLimitProbe(true, 29, 0));

        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();

        TenantPrincipal principal = new TenantPrincipal(
                userId, orgId, branchId, MembershipRole.ORG_OWNER,
                Set.of(PermissionKey.STUDENT_CREATE), false, false, "127.0.0.1");
        JwtTokenService.TokenPair tokens = new JwtTokenService.TokenPair(
                "jwt.access.token", 900, "tid.secret", 2592000);

        when(otpAuthService.verifyOtp("+919876543210", "123456", "Aarav", "Apex", "127.0.0.1"))
                .thenReturn(new OtpAuthService.AuthSessionResult(principal, tokens));

        mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"+919876543210","otp":"123456","ownerName":"Aarav","libraryName":"Apex"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().exists("Set-Cookie"))
                .andExpect(jsonPath("$.accessToken").value("jwt.access.token"))
                .andExpect(jsonPath("$.organizationId").value(orgId.toString()));

        // Rate limit exceeded -> RFC 7807 ProblemDetail 429 + Retry-After
        when(rateLimitService.tryConsume(anyString(), anyInt(), any()))
                .thenReturn(new RateLimitService.RateLimitProbe(false, 0, 42));

        mockMvc.perform(post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"9876543210\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "42"))
                .andExpect(jsonPath("$.title").value("Too many requests"));

        // Invalid token on protected endpoint -> RFC 7807 401
        when(rateLimitService.tryConsume(anyString(), anyInt(), any()))
                .thenReturn(new RateLimitService.RateLimitProbe(true, 119, 0));
        when(jwtTokenService.parseAndValidateAccessToken("bad.token"))
                .thenThrow(new com.librarysaas.security.exception.InvalidTokenException("Invalid JWT"));

        mockMvc.perform(post("/api/v1/protected/probe")
                        .header("Authorization", "Bearer bad.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.title").value("Authentication failed"))
                .andExpect(jsonPath("$.status").value(401));
    }
}
