package com.librarysaas.security;

import com.librarysaas.config.AppSecurityProperties;
import com.librarysaas.domain.util.UuidV7Generator;
import com.librarysaas.security.exception.StorageAccessException;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Private Cloudflare R2 / AWS S3 object storage service generating short-lived (5-minute)
 * tenant-scoped pre-signed PUT/GET URLs and uploading server-generated PDF receipts and CSV reports.
 */
@Service
public class PrivateStorageService {

    public enum AssetCategory {
        STUDENT_PHOTO("student-photos", Set.of("image/jpeg", "image/png", "image/webp")),
        AADHAAR_DOCUMENT("aadhaar-docs", Set.of("image/jpeg", "image/png", "image/webp", "application/pdf")),
        BRANCH_LOGO("branch-logos", Set.of("image/jpeg", "image/png", "image/webp")),
        BRANCH_SIGNATURE("branch-signatures", Set.of("image/jpeg", "image/png", "image/webp")),
        RECEIPT_PDF("receipt-pdfs", Set.of("application/pdf")),
        IMPORT_ERROR_CSV("import-errors", Set.of("text/csv"));

        private final String folder;
        private final Set<String> allowedContentTypes;

        AssetCategory(String folder, Set<String> allowedContentTypes) {
            this.folder = folder;
            this.allowedContentTypes = allowedContentTypes;
        }

        public String getFolder() {
            return folder;
        }

        public boolean supports(String contentType) {
            return allowedContentTypes.contains(contentType);
        }
    }

    public record PresignedUrlResult(
            String objectKey,
            String url,
            Instant expiresAt
    ) {
    }

    private final AppSecurityProperties properties;
    private final S3Presigner presigner;
    private final S3Client s3Client;

    @Autowired
    public PrivateStorageService(AppSecurityProperties properties) {
        this(properties, buildDefaultPresigner(properties), buildDefaultS3Client(properties));
    }

    PrivateStorageService(AppSecurityProperties properties, S3Presigner presigner, S3Client s3Client) {
        this.properties = properties;
        this.presigner = presigner;
        this.s3Client = s3Client;
    }

    private static S3Presigner buildDefaultPresigner(AppSecurityProperties properties) {
        AppSecurityProperties.Storage s = properties.getStorage();
        S3Presigner.Builder builder = S3Presigner.builder()
                .region(Region.of(s.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(
                                s.getAccessKeyId() != null ? s.getAccessKeyId() : "",
                                s.getSecretAccessKey() != null ? s.getSecretAccessKey() : ""
                        )))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(s.isPathStyleAccess())
                        .build());

        if (s.getEndpoint() != null && !s.getEndpoint().isBlank()) {
            builder.endpointOverride(URI.create(s.getEndpoint()));
        }
        return builder.build();
    }

    private static S3Client buildDefaultS3Client(AppSecurityProperties properties) {
        AppSecurityProperties.Storage s = properties.getStorage();
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(s.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(
                                s.getAccessKeyId() != null ? s.getAccessKeyId() : "",
                                s.getSecretAccessKey() != null ? s.getSecretAccessKey() : ""
                        )))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(s.isPathStyleAccess())
                        .build());

        if (s.getEndpoint() != null && !s.getEndpoint().isBlank()) {
            builder.endpointOverride(URI.create(s.getEndpoint()));
        }
        return builder.build();
    }

    public PresignedUrlResult generateUploadUrl(
            UUID organizationId,
            UUID branchId,
            AssetCategory category,
            String contentType,
            String fileExtension
    ) {
        Objects.requireNonNull(organizationId, "organizationId must not be null");
        Objects.requireNonNull(branchId, "branchId must not be null");
        Objects.requireNonNull(category, "category must not be null");
        Objects.requireNonNull(contentType, "contentType must not be null");

        String normalizedMime = contentType.trim().toLowerCase(Locale.ROOT);
        if (!category.supports(normalizedMime)) {
            throw new IllegalArgumentException(
                    "Unsupported content type " + normalizedMime + " for asset category " + category);
        }

        String sanitizedExt = sanitizeExtension(fileExtension);
        String objectKey = buildObjectKey(organizationId, branchId, category, sanitizedExt);
        Duration ttl = Duration.ofMinutes(properties.getStorage().getPresignExpiryMinutes());

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(properties.getStorage().getBucket())
                .key(objectKey)
                .contentType(normalizedMime)
                .build();

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .putObjectRequest(putObjectRequest)
                .build();

        PresignedPutObjectRequest presigned = presigner.presignPutObject(presignRequest);
        return new PresignedUrlResult(objectKey, presigned.url().toString(), Instant.now().plus(ttl));
    }

    public PresignedUrlResult generateDownloadUrl(UUID organizationId, UUID branchId, String objectKey) {
        Objects.requireNonNull(organizationId, "organizationId must not be null");
        Objects.requireNonNull(branchId, "branchId must not be null");
        assertKeyBelongsToTenant(objectKey, organizationId, branchId);

        Duration ttl = Duration.ofMinutes(properties.getStorage().getPresignExpiryMinutes());
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(properties.getStorage().getBucket())
                .key(objectKey)
                .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .getObjectRequest(getObjectRequest)
                .build();

        PresignedGetObjectRequest presigned = presigner.presignGetObject(presignRequest);
        return new PresignedUrlResult(objectKey, presigned.url().toString(), Instant.now().plus(ttl));
    }

    public String putObjectBytes(
            UUID organizationId,
            UUID branchId,
            AssetCategory category,
            String fileNameWithExt,
            byte[] content,
            String contentType
    ) {
        Objects.requireNonNull(organizationId, "organizationId must not be null");
        Objects.requireNonNull(branchId, "branchId must not be null");
        Objects.requireNonNull(category, "category must not be null");
        Objects.requireNonNull(content, "content must not be null");
        String safeFile = fileNameWithExt.replaceAll("[^a-zA-Z0-9._-]", "_");
        String objectKey = "orgs/" + organizationId + "/branches/" + branchId
                + "/" + category.getFolder() + "/" + safeFile;

        PutObjectRequest putReq = PutObjectRequest.builder()
                .bucket(properties.getStorage().getBucket())
                .key(objectKey)
                .contentType(contentType)
                .build();
        s3Client.putObject(putReq, RequestBody.fromBytes(content));
        return objectKey;
    }

    public byte[] getObjectBytes(UUID organizationId, UUID branchId, String objectKey) {
        assertKeyBelongsToTenant(objectKey, organizationId, branchId);
        GetObjectRequest getReq = GetObjectRequest.builder()
                .bucket(properties.getStorage().getBucket())
                .key(objectKey)
                .build();
        return s3Client.getObjectAsBytes(getReq).asByteArray();
    }

    public void assertKeyBelongsToTenant(String objectKey, UUID organizationId, UUID branchId) {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("..")) {
            throw new StorageAccessException("Invalid object key");
        }
        String expectedPrefix = "orgs/" + organizationId + "/branches/" + branchId + "/";
        if (!objectKey.startsWith(expectedPrefix)) {
            throw new StorageAccessException("Object key does not belong to current tenant branch");
        }
    }

    private String buildObjectKey(
            UUID organizationId,
            UUID branchId,
            AssetCategory category,
            String sanitizedExt
    ) {
        return "orgs/" + organizationId
                + "/branches/" + branchId
                + "/" + category.getFolder()
                + "/" + UuidV7Generator.nextUuid() + "." + sanitizedExt;
    }

    private String sanitizeExtension(String fileExtension) {
        if (fileExtension == null || fileExtension.isBlank()) {
            throw new IllegalArgumentException("fileExtension must not be blank");
        }
        String ext = fileExtension.trim().toLowerCase(Locale.ROOT).replaceFirst("^\\.", "");
        if (!ext.matches("^[a-z0-9]{2,5}$")) {
            throw new IllegalArgumentException("Invalid file extension: " + fileExtension);
        }
        return ext;
    }

    @PreDestroy
    void close() {
        presigner.close();
        s3Client.close();
    }
}
