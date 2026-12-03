package com.librarysaas.security;

import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.security.exception.PiiEncryptionException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PiiEncryptionServiceTest {

    private PiiEncryptionService createService(String base64Key) {
        AppSecurityProperties props = new AppSecurityProperties();
        props.getPii().setAesKeyBase64(base64Key);
        PiiEncryptionService svc = new PiiEncryptionService(props);
        svc.initKey();
        return svc;
    }

    @Test
    void shouldEncryptDecryptRoundTripWithUniqueRandomIvAndDetectTampering() {
        String key = Base64.getEncoder().encodeToString(
                "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
        PiiEncryptionService service = createService(key);

        String aadhaar = "451289341209";
        String enc1 = service.encrypt(aadhaar);
        String enc2 = service.encrypt(aadhaar);

        assertThat(enc1).startsWith("v1:");
        assertThat(enc2).startsWith("v1:");
        assertThat(enc1).isNotEqualTo(enc2);
        assertThat(service.decrypt(enc1)).isEqualTo(aadhaar);
        assertThat(service.decrypt(enc2)).isEqualTo(aadhaar);

        // Tamper one byte in ciphertext -> GCM authentication tag must fail
        byte[] raw = Base64.getDecoder().decode(enc1.substring(3));
        raw[raw.length - 1] ^= 0x01;
        String tampered = "v1:" + Base64.getEncoder().encodeToString(raw);
        assertThatThrownBy(() -> service.decrypt(tampered))
                .isInstanceOf(PiiEncryptionException.class);
    }

    @Test
    void shouldValidateAadhaarLast4AndRejectInvalidKeyLength() {
        String validKey = Base64.getEncoder().encodeToString(
                "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
        PiiEncryptionService service = createService(validKey);

        assertThat(service.extractAadhaarLast4("4512-8934-1209")).isEqualTo("1209");
        assertThatThrownBy(() -> service.extractAadhaarLast4("12345"))
                .isInstanceOf(IllegalArgumentException.class);

        String shortKey = Base64.getEncoder().encodeToString("too-short".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> createService(shortKey))
                .isInstanceOf(IllegalStateException.class);
    }
}
