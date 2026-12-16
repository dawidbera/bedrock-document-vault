package com.vault.lambda;

import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Reads uploaded document payloads from Amazon S3 using AWS SDK v2.
 */
public class S3DocumentReader {

    private final S3Client s3Client;

    public S3DocumentReader(S3Client s3Client) {
        this.s3Client = Objects.requireNonNull(s3Client, "s3Client must not be null");
    }

    /**
     * Downloads an S3 object and decodes URL-encoded keys delivered by S3 event notifications.
     */
    public DocumentPayload readObject(String bucket, String rawKey) {
        String key = decodeS3Key(rawKey);
        ResponseBytes<GetObjectResponse> response = s3Client.getObjectAsBytes(
                GetObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .build()
        );
        GetObjectResponse metadata = response.response();
        String contentType = metadata.contentType() != null ? metadata.contentType() : "application/octet-stream";
        return new DocumentPayload(bucket, key, contentType, response.asByteArray());
    }

    /**
     * Decodes S3 event notification object keys where spaces may appear as {@code +}.
     */
    public static String decodeS3Key(String rawKey) {
        if (rawKey == null) {
            throw new IllegalArgumentException("S3 object key must not be null");
        }
        return URLDecoder.decode(rawKey, StandardCharsets.UTF_8);
    }

    /**
     * Downloaded S3 document bytes and metadata.
     */
    public record DocumentPayload(String bucket, String key, String contentType, byte[] bytes) {
    }
}
