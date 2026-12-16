package com.vault.backend.dto;

import java.time.Instant;

/**
 * Standard JSON error envelope returned for failed API requests.
 */
public record ApiErrorResponse(
        int status,
        String error,
        String message,
        Instant timestamp
) {
}
