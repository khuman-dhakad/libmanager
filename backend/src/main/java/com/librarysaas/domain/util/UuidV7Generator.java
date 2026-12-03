package com.librarysaas.domain.util;

import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.generator.BeforeExecutionGenerator;
import org.hibernate.generator.EventType;
import org.hibernate.generator.EventTypeSets;

import java.security.SecureRandom;
import java.util.EnumSet;
import java.util.UUID;

/**
 * Thread-safe, monotonic RFC 9562 UUIDv7 generator.
 * Uses 48-bit Unix epoch milliseconds, a 12-bit monotonic sub-millisecond counter,
 * and 62 cryptographic random bits.
 */
public final class UuidV7Generator implements BeforeExecutionGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static long lastTimestampMs = -1L;
    private static int sequence12Bit = 0;

    public static synchronized UUID nextUuid() {
        long nowMs = System.currentTimeMillis();
        if (nowMs == lastTimestampMs) {
            sequence12Bit = (sequence12Bit + 1) & 0x0FFF;
            if (sequence12Bit == 0) {
                while (nowMs <= lastTimestampMs) {
                    nowMs = System.currentTimeMillis();
                }
                lastTimestampMs = nowMs;
                sequence12Bit = RANDOM.nextInt(1024);
            }
        } else {
            if (nowMs < lastTimestampMs) {
                nowMs = lastTimestampMs;
                sequence12Bit = (sequence12Bit + 1) & 0x0FFF;
            } else {
                lastTimestampMs = nowMs;
                sequence12Bit = RANDOM.nextInt(1024);
            }
        }

        // Most significant 64 bits: 48-bit timestamp | 4-bit version (7) | 12-bit monotonic sequence
        long msb = ((nowMs & 0xFFFF_FFFF_FFFFL) << 16)
                | (0x7L << 12)
                | (sequence12Bit & 0x0FFFL);

        // Least significant 64 bits: 2-bit variant (10) | 62-bit random
        long randLow = RANDOM.nextLong();
        long lsb = (randLow & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L;

        return new UUID(msb, lsb);
    }

    @Override
    public Object generate(
            SharedSessionContractImplementor session,
            Object owner,
            Object currentValue,
            EventType eventType
    ) {
        return currentValue != null ? currentValue : nextUuid();
    }

    @Override
    public EnumSet<EventType> getEventTypes() {
        return EventTypeSets.INSERT_ONLY;
    }

    @Override
    public boolean allowAssignedIdentifiers() {
        return true;
    }
}
