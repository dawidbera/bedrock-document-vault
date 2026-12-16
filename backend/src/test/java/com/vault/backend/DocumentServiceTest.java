package com.vault.backend;

import com.vault.backend.config.AwsProperties;
import com.vault.backend.dto.DocumentResponse;
import com.vault.backend.exception.DocumentNotFoundException;
import com.vault.backend.exception.InvalidDocumentException;
import com.vault.backend.model.DocumentEntity;
import com.vault.backend.model.SummaryStatus;
import com.vault.backend.repository.DocumentRepository;
import com.vault.backend.service.BedrockOnDemandSummarizer;
import com.vault.backend.service.DocumentService;
import com.vault.backend.service.S3StorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    @Mock
    private DocumentRepository repository;
    @Mock
    private S3StorageService s3StorageService;
    @Mock
    private BedrockOnDemandSummarizer onDemandSummarizer;

    private final AwsProperties awsProperties = new AwsProperties(
            "us-east-1", null, "vault-bucket", "anthropic.claude-3-haiku-20240307-v1:0", null
    );

    @Test
    void sanitizesFilenameAndResolvesPdfContentType() {
        DocumentService service = new DocumentService(repository, s3StorageService, onDemandSummarizer, awsProperties);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "../../Q4 Report (Final).pdf",
                "application/octet-stream",
                "%PDF-1.4 sample".getBytes(StandardCharsets.UTF_8)
        );
        when(repository.save(any(DocumentEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        DocumentResponse response = service.uploadDocument(file);

        assertEquals("Q4_Report__Final_.pdf", response.filename());
        assertEquals("application/pdf", response.contentType());
        assertEquals(SummaryStatus.PENDING, response.summaryStatus());
    }

    @Test
    void throwsOnEmptyUpload() {
        DocumentService service = new DocumentService(repository, s3StorageService, onDemandSummarizer, awsProperties);
        MockMultipartFile empty = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);

        assertThrows(InvalidDocumentException.class, () -> service.uploadDocument(empty));
    }

    @Test
    void throwsNotFoundForMissingDocument() {
        DocumentService service = new DocumentService(repository, s3StorageService, onDemandSummarizer, awsProperties);
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThrows(DocumentNotFoundException.class, () -> service.getDocument(id));
    }
}
