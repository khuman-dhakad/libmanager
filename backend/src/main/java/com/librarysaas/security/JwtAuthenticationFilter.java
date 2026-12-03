package com.librarysaas.security;

import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.domain.entity.BranchMembership;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;
import com.librarysaas.repository.BranchMembershipRepository;
import com.librarysaas.repository.BranchRepository;
import com.librarysaas.security.exception.InvalidTokenException;
import com.librarysaas.security.exception.TenantAccessDeniedException;
import com.librarysaas.security.ratelimit.ApiRateLimitFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Validates JWT access tokens (Bearer header or HttpOnly cookie), validates {@code X-Branch-Id}
 * tenant/branch ownership, binds {@link TenantContextHolder} and {@link SecurityContextHolder},
 * and guarantees cleanup in {@code finally}.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String BRANCH_HEADER = "X-Branch-Id";

    private final JwtTokenService jwtTokenService;
    private final AppSecurityProperties properties;
    private final BranchRepository branchRepository;
    private final BranchMembershipRepository branchMembershipRepository;
    private final HandlerExceptionResolver exceptionResolver;

    public JwtAuthenticationFilter(
            JwtTokenService jwtTokenService,
            AppSecurityProperties properties,
            BranchRepository branchRepository,
            BranchMembershipRepository branchMembershipRepository,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver
    ) {
        this.jwtTokenService = jwtTokenService;
        this.properties = properties;
        this.branchRepository = branchRepository;
        this.branchMembershipRepository = branchMembershipRepository;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        try {
            String rawToken = resolveAccessToken(request);
            if (rawToken != null && !rawToken.isBlank()) {
                JwtTokenService.AccessTokenClaims claims = jwtTokenService.parseAndValidateAccessToken(rawToken);
                String clientIp = ApiRateLimitFilter.extractClientIp(request);
                List<GrantedAuthority> authorities = new ArrayList<>();
                TenantPrincipal principal;

                if (claims.isStudent()) {
                    principal = new TenantPrincipal(
                            null,
                            claims.organizationId(),
                            claims.branchId(),
                            null,
                            claims.permissions(),
                            false,
                            false,
                            clientIp,
                            claims.studentId()
                    );
                    authorities.add(new SimpleGrantedAuthority("ROLE_STUDENT"));
                } else {
                    UUID effectiveBranchId = resolveValidatedBranchId(request, claims);
                    principal = new TenantPrincipal(
                            claims.userId(),
                            claims.organizationId(),
                            effectiveBranchId,
                            claims.role(),
                            claims.permissions(),
                            claims.superAdmin(),
                            false,
                            clientIp,
                            null
                    );
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + claims.role().name()));
                    for (PermissionKey perm : claims.permissions()) {
                        authorities.add(new SimpleGrantedAuthority("PERM_" + perm.name()));
                    }
                }

                TenantContextHolder.set(principal);
                MDC.put("orgId", principal.organizationId().toString());
                if (principal.branchId() != null) {
                    MDC.put("branchId", principal.branchId().toString());
                }
                if (principal.userId() != null) {
                    MDC.put("userId", principal.userId().toString());
                }
                UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                        principal, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
            filterChain.doFilter(request, response);
        } catch (InvalidTokenException | TenantAccessDeniedException ex) {
            TenantContextHolder.clear();
            SecurityContextHolder.clearContext();
            exceptionResolver.resolveException(request, response, null, ex);
        } finally {
            TenantContextHolder.clear();
            SecurityContextHolder.clearContext();
            MDC.remove("orgId");
            MDC.remove("branchId");
            MDC.remove("userId");
        }
    }

    private UUID resolveValidatedBranchId(
            HttpServletRequest request,
            JwtTokenService.AccessTokenClaims claims
    ) {
        String headerVal = request.getHeader(BRANCH_HEADER);
        if (headerVal == null || headerVal.isBlank()) {
            return claims.branchId();
        }

        UUID requestedBranchId;
        try {
            requestedBranchId = UUID.fromString(headerVal.trim());
        } catch (IllegalArgumentException ex) {
            throw new TenantAccessDeniedException("Malformed X-Branch-Id header");
        }

        boolean belongsToOrg = Boolean.TRUE.equals(TenantContextHolder.runBypassingRls(() ->
                branchRepository.findByIdAndOrganizationId(requestedBranchId, claims.organizationId()).isPresent()));
        if (!belongsToOrg) {
            throw new TenantAccessDeniedException("Branch does not belong to current organization");
        }

        if (claims.role() == MembershipRole.ORG_OWNER || claims.superAdmin()) {
            return requestedBranchId;
        }

        if (claims.branchId() != null && claims.branchId().equals(requestedBranchId)) {
            return requestedBranchId;
        }

        List<BranchMembership> memberships = TenantContextHolder.runBypassingRls(() ->
                branchMembershipRepository.findByUserIdAndOrganizationIdAndActiveTrue(
                        claims.userId(), claims.organizationId()));

        boolean authorizedForBranch = memberships.stream().anyMatch(m ->
                m.getBranchId() == null || m.getBranchId().equals(requestedBranchId));
        if (!authorizedForBranch) {
            throw new TenantAccessDeniedException("User lacks membership access to requested branch");
        }
        return requestedBranchId;
    }

    public String resolveAccessToken(HttpServletRequest request) {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7).trim();
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            String cookieName = properties.getJwt().getAccessCookieName();
            for (Cookie cookie : cookies) {
                if (cookieName.equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }
}
