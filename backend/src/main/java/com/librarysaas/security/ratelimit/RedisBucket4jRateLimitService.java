package com.librarysaas.security.ratelimit;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.redis.lettuce.cas.LettuceBasedProxyManager;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Distributed Bucket4j sliding/greedy token-bucket rate limiter backed by Redis + Lettuce.
 * Initializes its Lettuce binary-codec connection lazily on first request.
 */
@Service
public class RedisBucket4jRateLimitService implements RateLimitService {

    private final RedisProperties redisProperties;
    private volatile RedisClient redisClient;
    private volatile StatefulRedisConnection<String, byte[]> connection;
    private volatile LettuceBasedProxyManager<String> proxyManager;

    public RedisBucket4jRateLimitService(RedisProperties redisProperties) {
        this.redisProperties = redisProperties;
    }

    @Override
    public RateLimitProbe tryConsume(String bucketKey, int capacity, Duration window) {
        LettuceBasedProxyManager<String> manager = getOrCreateProxyManager();
        BucketConfiguration config = BucketConfiguration.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(capacity)
                        .refillGreedy(capacity, window)
                        .build())
                .build();

        Bucket bucket = manager.builder().build(bucketKey, () -> config);
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        long retryAfterSeconds = probe.isConsumed()
                ? 0L
                : Math.max(1L, (long) Math.ceil(probe.getNanosToWaitForRefill() / 1_000_000_000.0));

        return new RateLimitProbe(probe.isConsumed(), probe.getRemainingTokens(), retryAfterSeconds);
    }

    private LettuceBasedProxyManager<String> getOrCreateProxyManager() {
        LettuceBasedProxyManager<String> existing = this.proxyManager;
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            if (this.proxyManager == null) {
                RedisURI.Builder uriBuilder = RedisURI.builder()
                        .withHost(redisProperties.getHost())
                        .withPort(redisProperties.getPort())
                        .withDatabase(redisProperties.getDatabase());
                if (redisProperties.getPassword() != null && !redisProperties.getPassword().isEmpty()) {
                    uriBuilder.withPassword(redisProperties.getPassword().toCharArray());
                }
                if (redisProperties.getTimeout() != null) {
                    uriBuilder.withTimeout(redisProperties.getTimeout());
                }

                this.redisClient = RedisClient.create(uriBuilder.build());
                this.connection = this.redisClient.connect(
                        RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE));
                this.proxyManager = LettuceBasedProxyManager.builderFor(this.connection)
                        .withExpirationStrategy(
                                ExpirationAfterWriteStrategy.basedOnTimeForRefillingBucketUpToMax(
                                        Duration.ofMinutes(15)))
                        .build();
            }
            return this.proxyManager;
        }
    }

    @PreDestroy
    void shutdown() {
        if (connection != null) {
            connection.close();
        }
        if (redisClient != null) {
            redisClient.shutdown(0, 2, TimeUnit.SECONDS);
        }
    }
}
