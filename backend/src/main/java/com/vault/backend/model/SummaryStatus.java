package com.vault.backend.model;

/**
 * Lifecycle status of asynchronous AWS Bedrock summarization for a document.
 */
public enum SummaryStatus {
    PENDING,
    PROCESSING,
    SUMMARIZED,
    FAILED
}
