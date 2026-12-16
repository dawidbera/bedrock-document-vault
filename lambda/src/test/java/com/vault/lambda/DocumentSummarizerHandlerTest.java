package com.vault.lambda;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.events.S3Event;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentSummarizerHandlerTest {

    @Mock
    private S3DocumentReader s3Reader;
    @Mock
    private BedrockSummarizerService summarizerService;
    @Mock
    private JdbcDocumentRepository repository;
    @Mock
    private Context context;

    private final LambdaConfig config = new LambdaConfig(
            "us-east-1", null, null, LambdaConfig.DEFAULT_MODEL_ID,
            "jdbc:postgresql://localhost:5432/document_vault", "user", "pass", 10_000
    );

    @Test
    void processesS3EventAndPersistsSummary() {
        DocumentSummarizerHandler handler = new DocumentSummarizerHandler(
                s3Reader, new TextExtractor(), summarizerService, repository, config
        );

        S3Event event = createS3Event("vault-bucket", "docs/annual+report.txt");
        byte[] content = "Revenue increased 20% in 2026 due to AI adoption.".getBytes(StandardCharsets.UTF_8);

        when(s3Reader.readObject("vault-bucket", "docs/annual report.txt"))
                .thenReturn(new S3DocumentReader.DocumentPayload(
                        "vault-bucket", "docs/annual report.txt", "text/plain", content));
        SummaryResult expected = new SummaryResult(
                "Revenue grew 20% in 2026. Growth was driven by AI adoption.",
                "finance, ai"
        );
        when(summarizerService.summarize("annual report.txt", "Revenue increased 20% in 2026 due to AI adoption."))
                .thenReturn(expected);
        when(repository.updateSummary("vault-bucket", "docs/annual report.txt", expected)).thenReturn(1);

        String outcome = handler.handleRequest(event, context);

        assertEquals("Processed 1 document(s)", outcome);
        verify(repository).markProcessing("vault-bucket", "docs/annual report.txt");
        verify(repository).updateSummary("vault-bucket", "docs/annual report.txt", expected);
    }

    @Test
    void marksDocumentFailedWhenBedrockThrows() {
        DocumentSummarizerHandler handler = new DocumentSummarizerHandler(
                s3Reader, new TextExtractor(), summarizerService, repository, config
        );

        S3Event event = createS3Event("vault-bucket", "docs/broken.txt");
        when(s3Reader.readObject("vault-bucket", "docs/broken.txt"))
                .thenReturn(new S3DocumentReader.DocumentPayload(
                        "vault-bucket", "docs/broken.txt", "text/plain", "Text".getBytes(StandardCharsets.UTF_8)));
        when(summarizerService.summarize(anyString(), anyString()))
                .thenThrow(new IllegalStateException("AccessDeniedException"));

        assertThrows(IllegalStateException.class, () -> handler.handleRequest(event, context));
        verify(repository).markFailed("vault-bucket", "docs/broken.txt", "AccessDeniedException");
    }

    private S3Event createS3Event(String bucket, String key) {
        S3EventNotification.S3BucketEntity bucketEntity = new S3EventNotification.S3BucketEntity(bucket, null, null);
        S3EventNotification.S3ObjectEntity objectEntity = new S3EventNotification.S3ObjectEntity(key, 128L, null, null, null);
        S3EventNotification.S3Entity s3Entity = new S3EventNotification.S3Entity(null, bucketEntity, objectEntity, "1.0");
        S3EventNotification.S3EventNotificationRecord record = new S3EventNotification.S3EventNotificationRecord(
                "us-east-1", "ObjectCreated:Put", "aws:s3", "2026-12-16T18:00:00Z", "2.1",
                null, null, s3Entity, null
        );
        return new S3Event(List.of(record));
    }
}
