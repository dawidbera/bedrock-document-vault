package com.vault.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AWS and LocalStack integration properties bound from {@code app.aws.*}.
 */
@ConfigurationProperties(prefix = "app.aws")
public record AwsProperties(
        String region,
        String endpointUrl,
        String s3Bucket,
        String bedrockModelId,
        String bedrockEndpointOverride
) {
}
