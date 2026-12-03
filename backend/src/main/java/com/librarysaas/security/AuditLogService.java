package com.librarysaas.security;

import com.librarysaas.domain.entity.AuditLog;
import com.librarysaas.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Append-only audit logger writing immutable security and domain records to {@code audit_logs}.
 * Automatically redacts sensitive secrets/PII keys before serialization.
 */
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "aadhaar", "aadhaarencrypted", "aadhaar_encrypted", "otp", "password", "token", "secret"
    );

    private final AuditLogRepository auditLogRepository;

    @Transactional(propagation = Propagation.REQUIRED)
    public AuditLog record(
            UUID organizationId,
            UUID branchId,
            UUID actorUserId,
            String actorIp,
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> beforeState,
            Map<String, Object> afterState
    ) {
        Objects.requireNonNull(organizationId, "organizationId must not be null");
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(entityType, "entityType must not be null");
        Objects.requireNonNull(entityId, "entityId must not be null");

        AuditLog entry = AuditLog.builder()
                .branchId(branchId)
                .actorUserId(actorUserId)
                .actorIp(actorIp)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .beforeState(sanitizeState(beforeState))
                .afterState(sanitizeState(afterState))
                .build();
        entry.setOrganizationId(organizationId);
        return auditLogRepository.save(entry);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public AuditLog recordCurrentContext(
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> beforeState,
            Map<String, Object> afterState
    ) {
        TenantPrincipal principal = TenantContextHolder.requireAuthenticated();
        return record(
                principal.organizationId(),
                principal.branchId(),
                principal.userId(),
                principal.clientIp(),
                action,
                entityType,
                entityId,
                beforeState,
                afterState
        );
    }

    private Map<String, Object> sanitizeState(Map<String, Object> state) {
        if (state == null) {
            return null;
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : state.entrySet()) {
            String key = entry.getKey();
            if (key != null && SENSITIVE_KEYS.contains(key.toLowerCase(Locale.ROOT))) {
                sanitized.put(key, "[REDACTED]");
            } else {
                sanitized.put(key, entry.getValue());
            }
        }
        return Collections.unmodifiableMap(sanitized);
    }
}
