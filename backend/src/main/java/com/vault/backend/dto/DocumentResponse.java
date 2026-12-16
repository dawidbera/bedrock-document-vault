package com.vault.backend.dto;

import com.vault.backend.model.DocumentEntity;
import com.vault.backend.model.SummaryStatus;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * API response DTO representing a stored document and its Bedrock AI summary.
 */
public record DocumentResponse(
        UUID id,
        String filename,
        String contentType,
        long fileSize,
        String s3Bucket,
        String s3Key,
        String aiSummary,
        List<String> aiTags,
        SummaryStatus summaryStatus,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt
) {
    public static DocumentResponse fromEntity(DocumentEntity entity) {
        List<String> tags = entity.getAiTags() == null || entity.getAiTags().isBlank()
                ? List.of()
                : Arrays.stream(entity.getAiTags().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();
        return new DocumentResponse(
                entity.getId(),
                entity.getFilename(),
                entity.getContentType(),
                entity.getFileSize(),
                entity.getS3Bucket(),
                entity.getS3Key(),
                entity.getAiSummary(),
                tags,
                entity.getSummaryStatus(),
                entity.getErrorMessage(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
