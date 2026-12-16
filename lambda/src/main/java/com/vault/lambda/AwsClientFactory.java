package com.vault.lambda;

import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClientBuilder;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;

import java.net.URI;

/**
 * Factory for AWS SDK v2 clients using lightweight URLConnection HTTP transport for fast Lambda cold starts.
 */
public final class AwsClientFactory {

    private AwsClientFactory() {
    }

    /**
     * Builds an S3 client configured for AWS or LocalStack when {@code awsEndpointUrl} is provided.
     */
    public static S3Client createS3Client(LambdaConfig config) {
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(config.awsRegion()))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .httpClientBuilder(UrlConnectionHttpClient.builder());

        if (config.awsEndpointUrl() != null) {
            builder.endpointOverride(URI.create(config.awsEndpointUrl()))
                    .forcePathStyle(true);
        }
        return builder.build();
    }

    /**
     * Builds a Bedrock Runtime client supporting optional endpoint override for LocalStack or stub servers.
     */
    public static BedrockRuntimeClient createBedrockClient(LambdaConfig config) {
        BedrockRuntimeClientBuilder builder = BedrockRuntimeClient.builder()
                .region(Region.of(config.awsRegion()))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .httpClientBuilder(UrlConnectionHttpClient.builder());

        String endpoint = config.bedrockEndpointOverride() != null
                ? config.bedrockEndpointOverride()
                : config.awsEndpointUrl();
        if (endpoint != null) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }
}
