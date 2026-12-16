package com.vault.lambda;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Extracts normalized plain text from uploaded text and PDF documents.
 */
public class TextExtractor {

    /**
     * Extracts readable text from raw file bytes using content type and file extension hints,
     * truncating safely to {@code maxChars} to fit LLM context budgets.
     */
    public String extractText(String key, String contentType, byte[] content, int maxChars) {
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("Document content is empty for key: " + key);
        }

        String rawText = isPdf(key, contentType, content)
                ? extractPdfText(content, key)
                : new String(content, StandardCharsets.UTF_8);

        String normalized = rawText
                .replace("\u0000", "")
                .replaceAll("\\r\\n?", "\n")
                .replaceAll("[ \\t]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();

        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("No extractable text found in document: " + key);
        }
        if (maxChars > 0 && normalized.length() > maxChars) {
            return normalized.substring(0, maxChars) + "\n[Truncated]";
        }
        return normalized;
    }

    private boolean isPdf(String key, String contentType, byte[] content) {
        String lowerKey = key != null ? key.toLowerCase(Locale.ROOT) : "";
        String lowerType = contentType != null ? contentType.toLowerCase(Locale.ROOT) : "";
        boolean magicHeader = content.length >= 4
                && content[0] == '%'
                && content[1] == 'P'
                && content[2] == 'D'
                && content[3] == 'F';
        return lowerKey.endsWith(".pdf") || lowerType.contains("application/pdf") || magicHeader;
    }

    private String extractPdfText(byte[] pdfBytes, String key) {
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(document);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to extract text from PDF: " + key, ex);
        }
    }
}
