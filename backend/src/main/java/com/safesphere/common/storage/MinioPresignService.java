package com.safesphere.common.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Generates AWS Signature Version 4 pre-signed PUT/GET URLs for MinIO/S3
 * using only standard JDK cryptography (no extra dependencies).
 */
@Service
public class MinioPresignService {

    private static final DateTimeFormatter AMZ_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final String endpoint;
    private final String bucket;
    private final String accessKey;
    private final String secretKey;
    private final String region;
    private final int expirySeconds;

    public MinioPresignService(
            @Value("${safesphere.minio.endpoint:http://localhost:9000}") String endpoint,
            @Value("${safesphere.minio.bucket:safesphere-evidence}") String bucket,
            @Value("${safesphere.minio.access-key:}") String accessKey,
            @Value("${safesphere.minio.secret-key:}") String secretKey,
            @Value("${safesphere.minio.region:us-east-1}") String region,
            @Value("${safesphere.minio.presign-expiry-seconds:300}") int expirySeconds
    ) {
        this.endpoint = endpoint.endsWith("/") ? endpoint.substring(0, endpoint.length() - 1) : endpoint;
        this.bucket = bucket;
        this.accessKey = accessKey != null ? accessKey : "";
        this.secretKey = secretKey != null ? secretKey : "";
        this.region = region;
        this.expirySeconds = Math.max(60, Math.min(expirySeconds, 3600));
    }

    public record PresignedUrlResult(
            boolean configured,
            String method,
            String objectKey,
            String url,
            Instant expiresAt,
            String message
    ) {
    }

    public boolean isConfigured() {
        return !accessKey.isBlank() && !secretKey.isBlank();
    }

    public String sanitizeAndScopeKey(UUID tenantId, String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new IllegalArgumentException("Object key must not be blank");
        }
        String normalized = rawKey.replace("\\", "/").trim();
        if (normalized.contains("..") || normalized.startsWith("/")) {
            throw new IllegalArgumentException("Invalid object key path");
        }
        String tenantPrefix = tenantId.toString() + "/";
        if (normalized.startsWith(tenantPrefix)) {
            return normalized;
        }
        return tenantPrefix + normalized;
    }

    public PresignedUrlResult createPresignedPutUrl(UUID tenantId, String rawKey) {
        String scopedKey = sanitizeAndScopeKey(tenantId, rawKey);
        return presign("PUT", scopedKey);
    }

    public PresignedUrlResult createPresignedGetUrl(UUID tenantId, String rawKey) {
        String scopedKey = sanitizeAndScopeKey(tenantId, rawKey);
        return presign("GET", scopedKey);
    }

    private PresignedUrlResult presign(String method, String objectKey) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(expirySeconds);
        if (!isConfigured()) {
            return new PresignedUrlResult(
                    false,
                    method,
                    objectKey,
                    null,
                    expiresAt,
                    "MINIO_NOT_CONFIGURED: Set MINIO_ACCESS_KEY and MINIO_SECRET_KEY to enable pre-signed evidence URLs"
            );
        }

        try {
            URI base = URI.create(endpoint);
            String host = base.getAuthority();
            String amzDate = AMZ_DATE.format(now);
            String dateStamp = DATE_STAMP.format(now);
            String credentialScope = dateStamp + "/" + region + "/s3/aws4_request";
            String credential = accessKey + "/" + credentialScope;

            String canonicalUri = "/" + bucket + "/" + encodePath(objectKey);
            String canonicalQuery = "X-Amz-Algorithm=AWS4-HMAC-SHA256"
                    + "&X-Amz-Credential=" + urlEncode(credential)
                    + "&X-Amz-Date=" + amzDate
                    + "&X-Amz-Expires=" + expirySeconds
                    + "&X-Amz-SignedHeaders=host";

            String canonicalHeaders = "host:" + host + "\n";
            String canonicalRequest = method + "\n"
                    + canonicalUri + "\n"
                    + canonicalQuery + "\n"
                    + canonicalHeaders + "\n"
                    + "host\n"
                    + "UNSIGNED-PAYLOAD";

            String stringToSign = "AWS4-HMAC-SHA256\n"
                    + amzDate + "\n"
                    + credentialScope + "\n"
                    + sha256Hex(canonicalRequest);

            byte[] signingKey = getSignatureKey(secretKey, dateStamp, region, "s3");
            String signature = HexFormat.of().formatHex(hmacSha256(signingKey, stringToSign));

            String finalUrl = endpoint + canonicalUri + "?" + canonicalQuery + "&X-Amz-Signature=" + signature;
            return new PresignedUrlResult(
                    true,
                    method,
                    objectKey,
                    finalUrl,
                    expiresAt,
                    "Pre-signed " + method + " URL generated"
            );
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate pre-signed MinIO URL", ex);
        }
    }

    private String encodePath(String path) {
        String[] parts = path.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append('/');
            sb.append(urlEncode(parts[i]));
        }
        return sb.toString();
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A")
                .replace("%7E", "~");
    }

    private String sha256Hex(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
    }

    private byte[] hmacSha256(byte[] key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    private byte[] getSignatureKey(String key, String dateStamp, String regionName, String serviceName) throws Exception {
        byte[] kSecret = ("AWS4" + key).getBytes(StandardCharsets.UTF_8);
        byte[] kDate = hmacSha256(kSecret, dateStamp);
        byte[] kRegion = hmacSha256(kDate, regionName);
        byte[] kService = hmacSha256(kRegion, serviceName);
        return hmacSha256(kService, "aws4_request");
    }
}
