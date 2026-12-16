package com.vault.lambda;

import java.util.Optional;

/**
 * Immutable runtime configuration loaded from Lambda environment variables.
 */
public record LambdaConfig(
        String awsRegion,
        String awsEndpointUrl,
        String bedrockEndpointOverride,
        String bedrockModelId,
        String dbJdbcUrl,
        String dbUser,
        String dbPassword,
        int maxInputChars
) {
    public static final String DEFAULT_REGION = "us-east-1";
    public static final String DEFAULT_MODEL_ID = "anthropic.claude-3-haiku-20240307-v1:0";
    public static final int DEFAULT_MAX_INPUT_CHARS = 12_000;

    /**
     * Loads configuration from process environment variables with safe defaults for local development.
     */
    public static LambdaConfig fromEnvironment() {
        return new LambdaConfig(
                envOrDefault("AWS_REGION", DEFAULT_REGION),
                blankToNull(System.getenv("AWS_ENDPOINT_URL")),
                blankToNull(System.getenv("BEDROCK_ENDPOINT_OVERRIDE")),
                envOrDefault("BEDROCK_MODEL_ID", DEFAULT_MODEL_ID),
                envOrDefault("DB_JDBC_URL", "jdbc:postgresql://localhost:5432/document_vault"),
                envOrDefault("DB_USER", "vault_user"),
                envOrDefault("DB_PASSWORD", "vault_pass"),
                parsePositiveInt(System.getenv("MAX_INPUT_CHARS"), DEFAULT_MAX_INPUT_CHARS)
        );
    }

    private static String envOrDefault(String key, String fallback) {
        return Optional.ofNullable(System.getenv(key))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .orElse(fallback);
    }

    private static String blankToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    private static int parsePositiveInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return parsed > 0 ? parsed : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
