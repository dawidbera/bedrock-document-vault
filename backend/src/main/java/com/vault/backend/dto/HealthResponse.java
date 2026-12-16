package com.vault.backend.dto;

import java.time.Instant;

/**
 * Service health payload returned by {@code GET /api/v1/health}.
 */
public record HealthResponse(
        String status,
        String service,
        String s3Bucket,
        String bedrockModelId,
        Instant timestamp
) {
}
