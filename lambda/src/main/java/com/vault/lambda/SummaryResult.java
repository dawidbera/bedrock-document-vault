package com.vault.lambda;

/**
 * Structured AI insight returned by AWS Bedrock for a processed document.
 */
public record SummaryResult(String summary, String tags) {
}
