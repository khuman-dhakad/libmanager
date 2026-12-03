package com.librarysaas.security.ratelimit;

import java.time.Duration;

public interface RateLimitService {

    record RateLimitProbe(
            boolean allowed,
            long remainingTokens,
            long retryAfterSeconds
    ) {
    }

    RateLimitProbe tryConsume(String bucketKey, int capacity, Duration window);
}
