package com.vault.lambda;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextExtractorTest {

    private final TextExtractor extractor = new TextExtractor();

    @Test
    void extractsAndNormalizesPlainText() {
        byte[] bytes = "Hello   Bedrock!\r\n\r\n\r\nThis is   a test document.".getBytes(StandardCharsets.UTF_8);

        String result = extractor.extractText("notes/sample.txt", "text/plain", bytes, 500);

        assertEquals("Hello Bedrock!\n\nThis is a test document.", result);
    }

    @Test
    void truncatesLongTextToMaxChars() {
        byte[] bytes = "A".repeat(100).getBytes(StandardCharsets.UTF_8);

        String result = extractor.extractText("notes/long.txt", "text/plain", bytes, 20);

        assertEquals("A".repeat(20) + "\n[Truncated]", result);
    }

    @Test
    void extractsTextFromRealPdfDocument() throws Exception {
        ByteArrayOutputStream pdfOut = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("Quarterly Cloud Architecture Report for Document Vault.");
                cs.endText();
            }
            doc.save(pdfOut);
        }

        String result = extractor.extractText("reports/q4.pdf", "application/pdf", pdfOut.toByteArray(), 5000);

        assertTrue(result.contains("Quarterly Cloud Architecture Report for Document Vault."));
    }

    @Test
    void throwsOnEmptyPayload() {
        assertThrows(IllegalArgumentException.class,
                () -> extractor.extractText("empty.txt", "text/plain", new byte[0], 500));
    }
}
