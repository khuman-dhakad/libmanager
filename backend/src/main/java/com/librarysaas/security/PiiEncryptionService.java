package com.librarysaas.security;

import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.security.exception.PiiEncryptionException;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

/**
 * Field-level AES-256-GCM encryption service for sensitive PII such as Aadhaar numbers.
 * Uses a fresh 12-byte random IV per record and a 128-bit GCM authentication tag.
 */
@Service
public class PiiEncryptionService {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String VERSION_PREFIX = "v1:";
    private static final int KEY_BYTES = 32;
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;

    private final AppSecurityProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();
    private SecretKey masterKey;

    public PiiEncryptionService(AppSecurityProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    void initKey() {
        String base64Key = properties.getPii().getAesKeyBase64();
        if (base64Key == null || base64Key.isBlank()) {
            throw new IllegalStateException("app.security.pii.aes-key-base64 must be configured");
        }
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("app.security.pii.aes-key-base64 is not valid Base64", ex);
        }
        if (keyBytes.length != KEY_BYTES) {
            throw new IllegalStateException(
                    "AES-256-GCM master key must decode to exactly 32 bytes, got: " + keyBytes.length);
        }
        this.masterKey = new SecretKeySpec(keyBytes, "AES");
    }

    public String encrypt(String plaintext) {
        if (plaintext == null) {
            return null;
        }
        if (masterKey == null) {
            initKey();
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            ByteBuffer buffer = ByteBuffer.allocate(iv.length + ciphertext.length);
            buffer.put(iv);
            buffer.put(ciphertext);
            return VERSION_PREFIX + Base64.getEncoder().encodeToString(buffer.array());
        } catch (GeneralSecurityException ex) {
            throw new PiiEncryptionException("Failed to encrypt PII payload", ex);
        }
    }

    public String decrypt(String encryptedPayload) {
        if (encryptedPayload == null) {
            return null;
        }
        if (masterKey == null) {
            initKey();
        }
        if (!encryptedPayload.startsWith(VERSION_PREFIX)) {
            throw new PiiEncryptionException("Unsupported or corrupted PII ciphertext prefix");
        }
        try {
            byte[] combined = Base64.getDecoder().decode(encryptedPayload.substring(VERSION_PREFIX.length()));
            if (combined.length <= GCM_IV_LENGTH_BYTES + (GCM_TAG_LENGTH_BITS / 8)) {
                throw new PiiEncryptionException("Corrupted PII ciphertext length");
            }
            ByteBuffer buffer = ByteBuffer.wrap(combined);
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            buffer.get(iv);
            byte[] ciphertext = new byte[buffer.remaining()];
            buffer.get(ciphertext);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] plainBytes = cipher.doFinal(ciphertext);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | GeneralSecurityException ex) {
            throw new PiiEncryptionException("Failed to decrypt or authenticate PII payload", ex);
        }
    }

    public String extractAadhaarLast4(String rawAadhaar) {
        Objects.requireNonNull(rawAadhaar, "Aadhaar number must not be null");
        String digits = rawAadhaar.replaceAll("[\\s-]", "");
        if (!digits.matches("\\d{12}")) {
            throw new IllegalArgumentException("Aadhaar number must contain exactly 12 digits");
        }
        return digits.substring(8);
    }
}
