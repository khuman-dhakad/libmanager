package com.librarysaas.domain.util;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UuidV7GeneratorTest {

    @Test
    void shouldGenerateMonotonicRfc9562UuidV7Values() {
        Set<UUID> seen = new HashSet<>();
        UUID previous = null;

        for (int i = 0; i < 5000; i++) {
            UUID current = UuidV7Generator.nextUuid();
            assertThat(current.version()).isEqualTo(7);
            assertThat(current.variant()).isEqualTo(2);
            assertThat(seen.add(current)).isTrue();
            if (previous != null) {
                assertThat(Long.compareUnsigned(current.getMostSignificantBits(), previous.getMostSignificantBits()))
                        .isGreaterThanOrEqualTo(0);
            }
            previous = current;
        }
    }
}
