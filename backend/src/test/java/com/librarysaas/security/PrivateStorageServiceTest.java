package com.librarysaas.security;

import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.security.PrivateStorageService.AssetCategory;
import com.librarysaas.security.PrivateStorageService.PresignedUrlResult;
import com.librarysaas.security.exception.StorageAccessException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PrivateStorageServiceTest {

    private PrivateStorageService createService() {
        AppSecurityProperties props = new AppSecurityProperties();
        props.getStorage().setEndpoint("https://12345.r2.cloudflarestorage.com");
        props.getStorage().setBucket("libmanager-private");
        props.getStorage().setRegion("auto");
        props.getStorage().setAccessKeyId("test-access-key");
        props.getStorage().setSecretAccessKey("test-secret-key");
        props.getStorage().setPresignExpiryMinutes(5);
        props.getStorage().setPathStyleAccess(true);
        return new PrivateStorageService(props);
    }

    @Test
    void shouldGenerateFiveMinuteTenantScopedPresignedPutAndGetUrls() {
        PrivateStorageService storage = createService();
        UUID orgA = UUID.randomUUID();
        UUID branchA = UUID.randomUUID();
        UUID orgB = UUID.randomUUID();

        PresignedUrlResult upload = storage.generateUploadUrl(
                orgA, branchA, AssetCategory.AADHAAR_DOCUMENT, "application/pdf", "pdf");

        assertThat(upload.objectKey()).startsWith("orgs/" + orgA + "/branches/" + branchA + "/aadhaar-docs/");
        assertThat(upload.objectKey()).endsWith(".pdf");
        assertThat(upload.url()).contains("X-Amz-Expires=300");
        assertThat(Duration.between(Instant.now(), upload.expiresAt()).toMinutes()).isBetween(4L, 5L);

        PresignedUrlResult download = storage.generateDownloadUrl(orgA, branchA, upload.objectKey());
        assertThat(download.url()).contains("X-Amz-Expires=300");

        // Cross-tenant download key must be rejected
        assertThatThrownBy(() -> storage.generateDownloadUrl(orgB, branchA, upload.objectKey()))
                .isInstanceOf(StorageAccessException.class);

        // Path traversal must be rejected
        assertThatThrownBy(() -> storage.generateDownloadUrl(
                orgA, branchA, "orgs/" + orgA + "/branches/" + branchA + "/../../secret.pdf"))
                .isInstanceOf(StorageAccessException.class);
    }

    @Test
    void shouldRejectDisallowedContentTypes() {
        PrivateStorageService storage = createService();
        assertThatThrownBy(() -> storage.generateUploadUrl(
                UUID.randomUUID(), UUID.randomUUID(), AssetCategory.STUDENT_PHOTO, "text/html", "html"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
