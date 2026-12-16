package com.vault.lambda;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.InvokeModelRequest;
import software.amazon.awssdk.services.bedrockruntime.model.InvokeModelResponse;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Invokes AWS Bedrock Foundation Models (Claude or Llama) via AWS SDK v2 to generate
 * a 2-sentence document summary and concise category tags.
 */
public class BedrockSummarizerService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern SUMMARY_LINE = Pattern.compile("(?im)^summary\\s*:\\s*(.+)$");
    private static final Pattern TAGS_LINE = Pattern.compile("(?im)^tags\\s*:\\s*(.+)$");

    private final BedrockRuntimeClient bedrockClient;
    private final String modelId;

    public BedrockSummarizerService(BedrockRuntimeClient bedrockClient, String modelId) {
        this.bedrockClient = Objects.requireNonNull(bedrockClient, "bedrockClient must not be null");
        this.modelId = Objects.requireNonNull(modelId, "modelId must not be null");
    }

    /**
     * Sends document text to AWS Bedrock and parses the resulting 2-sentence summary and tags.
     */
    public SummaryResult summarize(String filename, String documentText) {
        String prompt = buildPrompt(filename, documentText);
        String requestPayload = buildModelRequestBody(prompt);

        InvokeModelRequest request = InvokeModelRequest.builder()
                .modelId(modelId)
                .contentType("application/json")
                .accept("application/json")
                .body(SdkBytes.fromString(requestPayload, StandardCharsets.UTF_8))
                .build();

        InvokeModelResponse response = bedrockClient.invokeModel(request);
        String responseJson = response.body().asString(StandardCharsets.UTF_8);
        String completionText = extractCompletionText(responseJson);
        return parseSummaryResult(completionText);
    }

    /**
     * Builds the instruction prompt enforcing a concise 2-sentence summary plus category tags.
     */
    String buildPrompt(String filename, String documentText) {
        return """
                You are an AI document analyst for a secure document vault.
                Analyze the document below and respond with valid JSON containing exactly two keys:
                - "summary": a clear, factual summary in exactly 2 sentences.
                - "tags": 2 to 4 short lowercase category tags separated by commas.

                Document filename: %s

                Document content:
                %s
                """.formatted(filename, documentText);
    }

    String buildModelRequestBody(String prompt) {
        try {
            ObjectNode root = MAPPER.createObjectNode();
            String lowerModel = modelId.toLowerCase(Locale.ROOT);
            if (lowerModel.startsWith("meta.llama")) {
                root.put("prompt", prompt);
                root.put("max_gen_len", 300);
                root.put("temperature", 0.2);
            } else {
                // Default to Anthropic Claude Messages API schema used by Bedrock Claude 3 models
                root.put("anthropic_version", "bedrock-2023-05-31");
                root.put("max_tokens", 300);
                root.put("temperature", 0.2);
                ArrayNode messages = root.putArray("messages");
                ObjectNode userMsg = messages.addObject();
                userMsg.put("role", "user");
                userMsg.put("content", prompt);
            }
            return MAPPER.writeValueAsString(root);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize Bedrock request payload", ex);
        }
    }

    String extractCompletionText(String responseJson) {
        try {
            JsonNode root = MAPPER.readTree(responseJson);
            if (root.has("content") && root.get("content").isArray() && !root.get("content").isEmpty()) {
                JsonNode first = root.get("content").get(0);
                if (first.has("text")) {
                    return first.get("text").asText();
                }
            }
            if (root.has("generation")) {
                return root.get("generation").asText();
            }
            if (root.has("completion")) {
                return root.get("completion").asText();
            }
            if (root.has("outputText")) {
                return root.get("outputText").asText();
            }
            throw new IllegalStateException("Unsupported Bedrock response shape: " + responseJson);
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse Bedrock JSON response", ex);
        }
    }

    SummaryResult parseSummaryResult(String completionText) {
        String cleaned = completionText == null ? "" : completionText.trim();
        // Strip markdown code fences if the model wrapped its JSON output
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.replaceAll("^```[a-zA-Z]*\\s*", "").replaceAll("\\s*```$", "").trim();
        }

        try {
            int jsonStart = cleaned.indexOf('{');
            int jsonEnd = cleaned.lastIndexOf('}');
            if (jsonStart >= 0 && jsonEnd > jsonStart) {
                JsonNode node = MAPPER.readTree(cleaned.substring(jsonStart, jsonEnd + 1));
                String summary = node.path("summary").asText("").trim();
                String tags = node.path("tags").asText("").trim();
                if (!summary.isEmpty()) {
                    return new SummaryResult(summary, tags.isEmpty() ? "document" : tags);
                }
            }
        } catch (Exception ignored) {
            // Fall through to text/regex parsing if model returned plain prose
        }

        Matcher summaryMatcher = SUMMARY_LINE.matcher(cleaned);
        Matcher tagsMatcher = TAGS_LINE.matcher(cleaned);
        if (summaryMatcher.find()) {
            String summary = summaryMatcher.group(1).trim();
            String tags = tagsMatcher.find() ? tagsMatcher.group(1).trim() : "document";
            return new SummaryResult(summary, tags);
        }

        if (cleaned.isEmpty()) {
            throw new IllegalStateException("Bedrock returned an empty summary");
        }
        return new SummaryResult(cleaned, "document");
    }
}
