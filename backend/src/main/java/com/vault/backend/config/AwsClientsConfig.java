package com.vault.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClientBuilder;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;

import java.net.URI;

/**
 * Configures AWS SDK v2 clients with optional LocalStack endpoint overrides.
 */
@Configuration
public class AwsClientsConfig {

    @Bean
    public S3Client s3Client(AwsProperties props) {
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(props.region()))
                .credentialsProvider(DefaultCredentialsProvider.create());

        if (hasText(props.endpointUrl())) {
            builder.endpointOverride(URI.create(props.endpointUrl()))
                    .forcePathStyle(true);
        }
        return builder.build();
    }

    @Bean
    public BedrockRuntimeClient bedrockRuntimeClient(AwsProperties props) {
        BedrockRuntimeClientBuilder builder = BedrockRuntimeClient.builder()
                .region(Region.of(props.region()))
                .credentialsProvider(DefaultCredentialsProvider.create());

        String endpoint = hasText(props.bedrockEndpointOverride())
                ? props.bedrockEndpointOverride()
                : props.endpointUrl();
        if (hasText(endpoint)) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
