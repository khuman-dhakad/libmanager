package com.librarysaas.service.cache;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;

/**
 * Invalidates branch-scoped Dashboard Overview Redis keys (60s TTL) on mutations.
 */
@Component
@RequiredArgsConstructor
public class DashboardCacheInvalidator {

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String KEY_PREFIX = "dash:overview:";

    private final StringRedisTemplate redisTemplate;

    public String overviewKey(UUID organizationId, UUID branchId, LocalDate dateIst) {
        return KEY_PREFIX + organizationId + ":" + branchId + ":" + dateIst;
    }

    public void invalidateBranch(UUID organizationId, UUID branchId) {
        if (organizationId == null || branchId == null) {
            return;
        }
        String pattern = KEY_PREFIX + organizationId + ":" + branchId + ":*";
        Set<String> keys = redisTemplate.keys(pattern);
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        } else {
            redisTemplate.delete(overviewKey(organizationId, branchId, LocalDate.now(IST)));
        }
    }
}
