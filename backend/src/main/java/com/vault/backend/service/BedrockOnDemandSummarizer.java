package com.vault.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vault.backend.config.AwsProperties;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.InvokeModelRequest;
import software.amazon.awssdk.services.bedrockruntime.model.InvokeModelResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * On-demand Bedrock Runtime summarizer used when manually re-triggering summarization via REST.
 */
@Service
public class BedrockOnDemandSummarizer {

    private static final int MAX_INPUT_CHARS = 12_000;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final BedrockRuntimeClient bedrockClient;
    private final AwsProperties awsProperties;

    public BedrockOnDemandSummarizer(BedrockRuntimeClient bedrockClient, AwsProperties awsProperties) {
        this.bedrockClient = bedrockClient;
        this.awsProperties = awsProperties;
    }

    /**
     * Extracts readable text from document bytes and invokes AWS Bedrock for a 2-sentence summary and tags.
     */
    public SummaryOutput summarize(String filename, String contentType, byte[] bytes) {
        String text = extractText(filename, contentType, bytes);
        String prompt = """
                Analyze this document and respond with valid JSON containing two keys:
                - "summary": exactly 2 concise sentences summarizing the document.
                - "tags": 2 to 4 lowercase comma-separated tags.

                Filename: %s
                Content:
                %s
                """.formatted(filename, text);

        String bodyJson = buildRequestBody(prompt);
        InvokeModelResponse response = bedrockClient.invokeModel(
                InvokeModelRequest.builder()
                        .modelId(awsProperties.bedrockModelId())
                        .contentType("application/json")
                        .accept("application/json")
                        .body(SdkBytes.fromString(bodyJson, StandardCharsets.UTF_8))
                        .build()
        );
        return parseResponse(response.body().asString(StandardCharsets.UTF_8));
    }

    private String extractText(String filename, String contentType, byte[] bytes) {
        String lowerName = filename != null ? filename.toLowerCase(Locale.ROOT) : "";
        String lowerType = contentType != null ? contentType.toLowerCase(Locale.ROOT) : "";
        String text;
        if (lowerName.endsWith(".pdf") || lowerType.contains("application/pdf")) {
            try (PDDocument doc = Loader.loadPDF(bytes)) {
                text = new PDFTextStripper().getText(doc);
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to read PDF document: " + filename, ex);
            }
        } else {
            text = new String(bytes, StandardCharsets.UTF_8);
        }
        String normalized = text.replaceAll("\\s+", " ").trim();
        return normalized.length() > MAX_INPUT_CHARS ? normalized.substring(0, MAX_INPUT_CHARS) : normalized;
    }

    private String buildRequestBody(String prompt) {
        try {
            ObjectNode root = MAPPER.createObjectNode();
            String modelId = awsProperties.bedrockModelId().toLowerCase(Locale.ROOT);
            if (modelId.startsWith("meta.llama")) {
                root.put("prompt", prompt);
                root.put("max_gen_len", 300);
                root.put("temperature", 0.2);
            } else {
                root.put("anthropic_version", "bedrock-2023-05-31");
                root.put("max_tokens", 300);
                root.put("temperature", 0.2);
                ArrayNode messages = root.putArray("messages");
                ObjectNode msg = messages.addObject();
                msg.put("role", "user");
                msg.put("content", prompt);
            }
            return MAPPER.writeValueAsString(root);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize Bedrock payload", ex);
        }
    }

    private SummaryOutput parseResponse(String rawJson) {
        try {
            JsonNode root = MAPPER.readTree(rawJson);
            String text;
            if (root.has("content") && root.get("content").isArray() && !root.get("content").isEmpty()) {
                text = root.get("content").get(0).path("text").asText("");
            } else if (root.has("generation")) {
                text = root.get("generation").asText("");
            } else {
                text = rawJson;
            }
            int start = text.indexOf('{');
            int end = text.lastIndexOf('}');
            if (start >= 0 && end > start) {
                JsonNode parsed = MAPPER.readTree(text.substring(start, end + 1));
                String summary = parsed.path("summary").asText("").trim();
                String tags = parsed.path("tags").asText("document").trim();
                if (!summary.isEmpty()) {
                    return new SummaryOutput(summary, tags.isEmpty() ? "document" : tags);
                }
            }
            return new SummaryOutput(text.trim(), "document");
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse Bedrock response", ex);
        }
    }

    public record SummaryOutput(String summary, String tags) {
    }
}
