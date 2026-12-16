package com.vault.backend.controller;

import com.vault.backend.config.AwsProperties;
import com.vault.backend.dto.HealthResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Lightweight health endpoint exposing active S3 bucket and Bedrock model metadata.
 */
@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    private final AwsProperties awsProperties;

    public HealthController(AwsProperties awsProperties) {
        this.awsProperties = awsProperties;
    }

    @GetMapping
    public HealthResponse health() {
        return new HealthResponse(
                "UP",
                "bedrock-document-vault",
                awsProperties.s3Bucket(),
                awsProperties.bedrockModelId(),
                Instant.now()
        );
    }
}
