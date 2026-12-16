package com.vault.lambda;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockSummarizerServiceTest {

    @Test
    void invokesRealBedrockSdkAgainstStubEndpointForClaudeModel() throws Exception {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/model/", exchange -> {
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String responseJson = """
                    {
                      "id": "msg_123",
                      "type": "message",
                      "role": "assistant",
                      "content": [
                        {
                          "type": "text",
                          "text": "{\\"summary\\": \\"This document outlines cloud migration milestones. It highlights S3 and RDS integration.\\", \\"tags\\": \\"cloud, architecture, aws\\"}"
                        }
                      ]
                    }
                    """;
            byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            BedrockRuntimeClient client = BedrockRuntimeClient.builder()
                    .region(Region.US_EAST_1)
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                    .endpointOverride(URI.create("http://localhost:" + server.getAddress().getPort()))
                    .httpClientBuilder(UrlConnectionHttpClient.builder())
                    .build();

            BedrockSummarizerService service = new BedrockSummarizerService(
                    client,
                    "anthropic.claude-3-haiku-20240307-v1:0"
            );

            SummaryResult result = service.summarize("architecture.txt", "Cloud migration milestones using S3 and RDS.");

            assertEquals("This document outlines cloud migration milestones. It highlights S3 and RDS integration.", result.summary());
            assertEquals("cloud, architecture, aws", result.tags());
            assertTrue(capturedBody.get().contains("bedrock-2023-05-31"));
            assertTrue(capturedBody.get().contains("architecture.txt"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void buildsLlamaPayloadAndParsesFencedResponse() {
        BedrockRuntimeClient mockClient = BedrockRuntimeClient.builder()
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .build();
        BedrockSummarizerService service = new BedrockSummarizerService(mockClient, "meta.llama3-8b-instruct-v1:0");

        String requestBody = service.buildModelRequestBody("Summarize this.");
        assertTrue(requestBody.contains("\"max_gen_len\":300"));

        SummaryResult parsed = service.parseSummaryResult("""
                ```json
                {"summary": "Sentence one. Sentence two.", "tags": "finance, q1"}
                ```
                """);
        assertEquals("Sentence one. Sentence two.", parsed.summary());
        assertEquals("finance, q1", parsed.tags());
    }
}
