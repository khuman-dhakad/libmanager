package com.librarysaas.security.ratelimit;

import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.security.TenantContextHolder;
import com.librarysaas.security.exception.RateLimitExceededException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;

/**
 * Enforces distributed Bucket4j + Redis rate limits across API and Auth endpoints.
 */
@Component
public class ApiRateLimitFilter extends OncePerRequestFilter {

    private final AppSecurityProperties properties;
    private final RateLimitService rateLimitService;
    private final HandlerExceptionResolver exceptionResolver;

    public ApiRateLimitFilter(
            AppSecurityProperties properties,
            RateLimitService rateLimitService,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver
    ) {
        this.properties = properties;
        this.rateLimitService = rateLimitService;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!properties.getRateLimit().isEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        boolean isAuthEndpoint = path.startsWith("/api/v1/auth/");
        int limit = isAuthEndpoint
                ? properties.getRateLimit().getAuthRequestsPerMinute()
                : properties.getRateLimit().getApiRequestsPerMinute();

        String subjectKey = resolveRateLimitSubject(request, isAuthEndpoint);
        String bucketKey = (isAuthEndpoint ? "rl:auth:" : "rl:api:") + subjectKey;

        RateLimitService.RateLimitProbe probe = rateLimitService.tryConsume(
                bucketKey, limit, Duration.ofMinutes(1));
        response.setHeader("X-Rate-Limit-Remaining", Long.toString(probe.remainingTokens()));

        if (!probe.allowed()) {
            exceptionResolver.resolveException(
                    request,
                    response,
                    null,
                    new RateLimitExceededException(
                            "API rate limit exceeded. Please slow down.",
                            probe.retryAfterSeconds()
                    )
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String resolveRateLimitSubject(HttpServletRequest request, boolean isAuthEndpoint) {
        if (!isAuthEndpoint) {
            UUID orgId = TenantContextHolder.getOrganizationId();
            UUID userId = TenantContextHolder.getUserId();
            if (orgId != null && userId != null) {
                return orgId + ":" + userId;
            }
        }
        return extractClientIp(request);
    }

    public static String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }
}
