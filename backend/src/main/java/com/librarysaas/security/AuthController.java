package com.librarysaas.security;

import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.security.ratelimit.ApiRateLimitFilter;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Phase 2 Mobile OTP + JWT session authentication endpoints.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final OtpAuthService otpAuthService;
    private final JwtTokenService jwtTokenService;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final AppSecurityProperties properties;

    public record SendOtpRequest(
            @NotBlank(message = "phone is required")
            String phone
    ) {
    }

    public record SendOtpResponse(
            String phone,
            long expiresInSeconds,
            String message
    ) {
    }

    public record VerifyOtpRequest(
            @NotBlank(message = "phone is required")
            String phone,
            @NotBlank(message = "otp is required")
            String otp,
            @Size(max = 255)
            String ownerName,
            @Size(max = 255)
            String libraryName
    ) {
    }

    public record RefreshTokenRequest(
            String refreshToken
    ) {
    }

    public record AuthTokenResponse(
            String accessToken,
            long accessExpiresInSeconds,
            String refreshToken,
            long refreshExpiresInSeconds,
            UUID userId,
            UUID organizationId,
            UUID branchId,
            MembershipRole role
    ) {
    }

    @PostMapping("/send-otp")
    public ResponseEntity<SendOtpResponse> sendOtp(
            @Valid @RequestBody SendOtpRequest request,
            HttpServletRequest httpRequest
    ) {
        String clientIp = ApiRateLimitFilter.extractClientIp(httpRequest);
        OtpAuthService.SendOtpResult result = otpAuthService.sendOtp(request.phone(), clientIp);
        return ResponseEntity.ok(new SendOtpResponse(
                PhoneNumberNormalizer.maskPhone(result.normalizedPhone()),
                result.expiresInSeconds(),
                "OTP dispatched successfully"
        ));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<AuthTokenResponse> verifyOtp(
            @Valid @RequestBody VerifyOtpRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String clientIp = ApiRateLimitFilter.extractClientIp(httpRequest);
        OtpAuthService.AuthSessionResult session = otpAuthService.verifyOtp(
                request.phone(),
                request.otp(),
                request.ownerName(),
                request.libraryName(),
                clientIp
        );

        writeTokenCookies(httpResponse, session.tokens());
        TenantPrincipal p = session.principal();
        return ResponseEntity.ok(new AuthTokenResponse(
                session.tokens().accessToken(),
                session.tokens().accessExpiresInSeconds(),
                session.tokens().refreshToken(),
                session.tokens().refreshExpiresInSeconds(),
                p.userId(),
                p.organizationId(),
                p.branchId(),
                p.role()
        ));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthTokenResponse> refresh(
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String refreshToken = resolveRefreshToken(request, httpRequest);
        String clientIp = ApiRateLimitFilter.extractClientIp(httpRequest);
        JwtTokenService.TokenPair rotated = jwtTokenService.rotateRefreshToken(refreshToken, clientIp);
        JwtTokenService.AccessTokenClaims claims = jwtTokenService.parseAndValidateAccessToken(rotated.accessToken());

        writeTokenCookies(httpResponse, rotated);
        return ResponseEntity.ok(new AuthTokenResponse(
                rotated.accessToken(),
                rotated.accessExpiresInSeconds(),
                rotated.refreshToken(),
                rotated.refreshExpiresInSeconds(),
                claims.userId(),
                claims.organizationId(),
                claims.branchId(),
                claims.role()
        ));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String refreshToken = resolveRefreshToken(request, httpRequest);
        String accessToken = jwtAuthenticationFilter.resolveAccessToken(httpRequest);
        jwtTokenService.revokeSession(refreshToken, accessToken);
        clearTokenCookies(httpResponse);
        return ResponseEntity.noContent().build();
    }

    private String resolveRefreshToken(RefreshTokenRequest body, HttpServletRequest request) {
        if (body != null && body.refreshToken() != null && !body.refreshToken().isBlank()) {
            return body.refreshToken().trim();
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            String cookieName = properties.getJwt().getRefreshCookieName();
            for (Cookie cookie : cookies) {
                if (cookieName.equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }

    private void writeTokenCookies(HttpServletResponse response, JwtTokenService.TokenPair tokens) {
        AppSecurityProperties.Jwt jwtCfg = properties.getJwt();

        ResponseCookie accessCookie = ResponseCookie.from(jwtCfg.getAccessCookieName(), tokens.accessToken())
                .httpOnly(true)
                .secure(jwtCfg.isCookieSecure())
                .sameSite("Lax")
                .path("/")
                .maxAge(tokens.accessExpiresInSeconds())
                .build();

        ResponseCookie refreshCookie = ResponseCookie.from(jwtCfg.getRefreshCookieName(), tokens.refreshToken())
                .httpOnly(true)
                .secure(jwtCfg.isCookieSecure())
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(tokens.refreshExpiresInSeconds())
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
    }

    private void clearTokenCookies(HttpServletResponse response) {
        AppSecurityProperties.Jwt jwtCfg = properties.getJwt();

        ResponseCookie clearAccess = ResponseCookie.from(jwtCfg.getAccessCookieName(), "")
                .httpOnly(true)
                .secure(jwtCfg.isCookieSecure())
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build();

        ResponseCookie clearRefresh = ResponseCookie.from(jwtCfg.getRefreshCookieName(), "")
                .httpOnly(true)
                .secure(jwtCfg.isCookieSecure())
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(0)
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, clearAccess.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, clearRefresh.toString());
    }
}
