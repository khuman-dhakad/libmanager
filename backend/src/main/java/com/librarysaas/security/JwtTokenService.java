package com.librarysaas.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.domain.enums.MembershipRole;
import com.librarysaas.domain.enums.PermissionKey;
import com.librarysaas.domain.util.UuidV7Generator;
import com.librarysaas.security.exception.InvalidTokenException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Issues and validates short-lived HMAC JWT access tokens (15 min) for both Staff/Owner
 * accounts and Student Portal logins, plus Redis-backed rotating refresh tokens.
 */
@Service
@RequiredArgsConstructor
public class JwtTokenService {

    private static final String REFRESH_KEY_PREFIX = "auth:refresh:";
    private static final String REFRESH_USED_PREFIX = "auth:refresh:used:";
    private static final String REFRESH_FAMILY_PREFIX = "auth:refresh:family:";
    private static final String ACCESS_BLACKLIST_PREFIX = "auth:blacklist:";

    private final AppSecurityProperties properties;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final SecureRandom secureRandom = new SecureRandom();

    private SecretKey signingKey;

    public record AccessTokenClaims(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            MembershipRole role,
            Set<PermissionKey> permissions,
            boolean superAdmin,
            UUID studentId,
            String jti,
            Instant expiresAt
    ) {
        public AccessTokenClaims(
                UUID userId,
                UUID organizationId,
                UUID branchId,
                MembershipRole role,
                Set<PermissionKey> permissions,
                boolean superAdmin,
                String jti,
                Instant expiresAt
        ) {
            this(userId, organizationId, branchId, role, permissions, superAdmin, null, jti, expiresAt);
        }

        public boolean isStudent() {
            return studentId != null;
        }
    }

    public record TokenPair(
            String accessToken,
            long accessExpiresInSeconds,
            String refreshToken,
            long refreshExpiresInSeconds
    ) {
    }

    public record StoredRefreshRecord(
            String secretHash,
            UUID userId,
            UUID organizationId,
            UUID branchId,
            MembershipRole role,
            Set<String> permissions,
            boolean superAdmin,
            UUID studentId,
            String familyId
    ) {
    }

    @PostConstruct
    void initKey() {
        String secret = properties.getJwt().getSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.security.jwt.secret must be at least 32 bytes long");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    private SecretKey getSigningKey() {
        if (signingKey == null) {
            initKey();
        }
        return signingKey;
    }

    public TokenPair issueNewSession(TenantPrincipal principal) {
        Objects.requireNonNull(principal, "principal must not be null");
        String familyId = UuidV7Generator.nextUuid().toString();
        return issueTokenPairForFamily(principal, familyId);
    }

    public TokenPair issueStudentSession(UUID studentId, UUID organizationId, UUID branchId, String clientIp) {
        TenantPrincipal studentPrincipal = new TenantPrincipal(
                null,
                organizationId,
                branchId,
                null,
                Set.of(),
                false,
                false,
                clientIp,
                studentId
        );
        return issueNewSession(studentPrincipal);
    }

    public AccessTokenClaims parseAndValidateAccessToken(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidTokenException("Missing access token");
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .requireIssuer(properties.getJwt().getIssuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String jti = claims.getId();
            if (jti == null || Boolean.TRUE.equals(redisTemplate.hasKey(ACCESS_BLACKLIST_PREFIX + jti))) {
                throw new InvalidTokenException("Access token has been revoked");
            }

            UUID subjectId = UUID.fromString(claims.getSubject());
            UUID orgId = UUID.fromString(claims.get("org_id", String.class));
            String branchRaw = claims.get("branch_id", String.class);
            UUID branchId = (branchRaw != null && !branchRaw.isBlank()) ? UUID.fromString(branchRaw) : null;
            String tokenType = claims.get("token_type", String.class);

            if ("STUDENT".equals(tokenType)) {
                return new AccessTokenClaims(
                        null,
                        orgId,
                        branchId,
                        null,
                        Set.of(),
                        false,
                        subjectId,
                        jti,
                        claims.getExpiration().toInstant()
                );
            }

            MembershipRole role = MembershipRole.valueOf(claims.get("role", String.class));
            boolean superAdmin = Boolean.TRUE.equals(claims.get("super_admin", Boolean.class));

            @SuppressWarnings("unchecked")
            List<String> permNames = claims.get("perms", List.class);
            Set<PermissionKey> permissions = EnumSet.noneOf(PermissionKey.class);
            if (permNames != null) {
                for (String p : permNames) {
                    permissions.add(PermissionKey.valueOf(p));
                }
            }

            return new AccessTokenClaims(
                    subjectId,
                    orgId,
                    branchId,
                    role,
                    Set.copyOf(permissions),
                    superAdmin,
                    null,
                    jti,
                    claims.getExpiration().toInstant()
            );
        } catch (JwtException | IllegalArgumentException ex) {
            throw new InvalidTokenException("Invalid or expired access token");
        }
    }

    public TokenPair rotateRefreshToken(String rawRefreshToken, String clientIp) {
        ParsedRefreshToken parsed = parseRefreshTokenFormat(rawRefreshToken);
        String redisKey = REFRESH_KEY_PREFIX + parsed.tokenId();
        String json = redisTemplate.opsForValue().get(redisKey);

        if (json == null) {
            String compromisedFamily = redisTemplate.opsForValue().get(REFRESH_USED_PREFIX + parsed.tokenId());
            if (compromisedFamily != null) {
                revokeFamily(compromisedFamily);
            }
            throw new InvalidTokenException("Refresh token is invalid, expired, or already rotated");
        }

        StoredRefreshRecord stored = deserialize(json);
        if (!constantTimeEquals(stored.secretHash(), sha256Hex(parsed.secret()))) {
            revokeFamily(stored.familyId());
            throw new InvalidTokenException("Refresh token signature mismatch");
        }

        redisTemplate.delete(redisKey);
        Duration ttl = Duration.ofSeconds(properties.getJwt().getRefreshTokenTtlSeconds());
        redisTemplate.opsForValue().set(REFRESH_USED_PREFIX + parsed.tokenId(), stored.familyId(), ttl);

        Set<PermissionKey> perms = EnumSet.noneOf(PermissionKey.class);
        if (stored.permissions() != null) {
            for (String p : stored.permissions()) {
                perms.add(PermissionKey.valueOf(p));
            }
        }
        TenantPrincipal principal = new TenantPrincipal(
                stored.userId(),
                stored.organizationId(),
                stored.branchId(),
                stored.role(),
                perms,
                stored.superAdmin(),
                false,
                clientIp,
                stored.studentId()
        );
        return issueTokenPairForFamily(principal, stored.familyId());
    }

    public void revokeSession(String rawRefreshToken, String rawAccessToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            try {
                ParsedRefreshToken parsed = parseRefreshTokenFormat(rawRefreshToken);
                String json = redisTemplate.opsForValue().get(REFRESH_KEY_PREFIX + parsed.tokenId());
                if (json != null) {
                    StoredRefreshRecord stored = deserialize(json);
                    revokeFamily(stored.familyId());
                } else {
                    redisTemplate.delete(REFRESH_KEY_PREFIX + parsed.tokenId());
                }
            } catch (InvalidTokenException ignored) {
                // Ignore malformed token during best-effort logout cleanup
            }
        }

        if (rawAccessToken != null && !rawAccessToken.isBlank()) {
            try {
                AccessTokenClaims claims = parseAndValidateAccessToken(rawAccessToken);
                Duration remaining = Duration.between(Instant.now(), claims.expiresAt());
                if (!remaining.isNegative() && !remaining.isZero()) {
                    redisTemplate.opsForValue().set(ACCESS_BLACKLIST_PREFIX + claims.jti(), "1", remaining);
                }
            } catch (InvalidTokenException ignored) {
                // Already expired or invalid
            }
        }
    }

    private TokenPair issueTokenPairForFamily(TenantPrincipal principal, String familyId) {
        Instant now = Instant.now();
        long accessTtl = properties.getJwt().getAccessTokenTtlSeconds();
        long refreshTtl = properties.getJwt().getRefreshTokenTtlSeconds();
        String jti = UuidV7Generator.nextUuid().toString();

        List<String> permNames = principal.permissions().stream().map(Enum::name).sorted().toList();
        UUID subjectId = principal.isStudent() ? principal.studentId() : principal.userId();

        var jwtBuilder = Jwts.builder()
                .id(jti)
                .issuer(properties.getJwt().getIssuer())
                .subject(subjectId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(accessTtl)))
                .claim("org_id", principal.organizationId().toString())
                .claim("token_type", principal.isStudent() ? "STUDENT" : "STAFF")
                .claim("perms", permNames)
                .claim("super_admin", principal.superAdmin());

        if (principal.role() != null) {
            jwtBuilder.claim("role", principal.role().name());
        }
        if (principal.branchId() != null) {
            jwtBuilder.claim("branch_id", principal.branchId().toString());
        }

        String accessToken = jwtBuilder.signWith(getSigningKey()).compact();

        String tokenId = UuidV7Generator.nextUuid().toString();
        byte[] secretBytes = new byte[32];
        secureRandom.nextBytes(secretBytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(secretBytes);

        StoredRefreshRecord record = new StoredRefreshRecord(
                sha256Hex(secret),
                principal.userId(),
                principal.organizationId(),
                principal.branchId(),
                principal.role(),
                Set.copyOf(permNames),
                principal.superAdmin(),
                principal.studentId(),
                familyId
        );

        Duration refreshDuration = Duration.ofSeconds(refreshTtl);
        redisTemplate.opsForValue().set(REFRESH_KEY_PREFIX + tokenId, serialize(record), refreshDuration);
        String familyKey = REFRESH_FAMILY_PREFIX + familyId;
        redisTemplate.opsForSet().add(familyKey, tokenId);
        redisTemplate.expire(familyKey, refreshDuration);

        return new TokenPair(accessToken, accessTtl, tokenId + "." + secret, refreshTtl);
    }

    private void revokeFamily(String familyId) {
        String familyKey = REFRESH_FAMILY_PREFIX + familyId;
        Set<String> tokenIds = redisTemplate.opsForSet().members(familyKey);
        if (tokenIds != null) {
            for (String tid : tokenIds) {
                redisTemplate.delete(REFRESH_KEY_PREFIX + tid);
            }
        }
        redisTemplate.delete(familyKey);
    }

    private ParsedRefreshToken parseRefreshTokenFormat(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidTokenException("Missing refresh token");
        }
        int dotIdx = rawToken.indexOf('.');
        if (dotIdx <= 0 || dotIdx >= rawToken.length() - 1) {
            throw new InvalidTokenException("Malformed refresh token");
        }
        return new ParsedRefreshToken(rawToken.substring(0, dotIdx), rawToken.substring(dotIdx + 1));
    }

    private record ParsedRefreshToken(String tokenId, String secret) {
    }

    private String serialize(StoredRefreshRecord record) {
        try {
            return objectMapper.writeValueAsString(record);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize refresh token metadata", ex);
        }
    }

    private StoredRefreshRecord deserialize(String json) {
        try {
            return objectMapper.readValue(json, StoredRefreshRecord.class);
        } catch (JsonProcessingException ex) {
            throw new InvalidTokenException("Corrupted refresh token metadata");
        }
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }
}
