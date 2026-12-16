package com.vault.backend.service;

import com.vault.backend.config.AwsProperties;
import com.vault.backend.dto.DocumentResponse;
import com.vault.backend.exception.DocumentNotFoundException;
import com.vault.backend.exception.InvalidDocumentException;
import com.vault.backend.model.DocumentEntity;
import com.vault.backend.model.SummaryStatus;
import com.vault.backend.repository.DocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Coordinates document uploads to S3, metadata persistence in RDS, and Bedrock summarization queries.
 */
@Service
public class DocumentService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".txt", ".pdf", ".md", ".csv", ".json");
    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;

    private final DocumentRepository repository;
    private final S3StorageService s3StorageService;
    private final BedrockOnDemandSummarizer onDemandSummarizer;
    private final AwsProperties awsProperties;

    public DocumentService(
            DocumentRepository repository,
            S3StorageService s3StorageService,
            BedrockOnDemandSummarizer onDemandSummarizer,
            AwsProperties awsProperties
    ) {
        this.repository = repository;
        this.s3StorageService = s3StorageService;
        this.onDemandSummarizer = onDemandSummarizer;
        this.awsProperties = awsProperties;
    }

    /**
     * Validates and stores an uploaded file in S3 and saves its initial {@code PENDING} record in RDS.
     */
    @Transactional
    public DocumentResponse uploadDocument(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidDocumentException("Uploaded file must not be empty");
        }
        String originalFilename = sanitizeFilename(file.getOriginalFilename());
        validateExtension(originalFilename);
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new InvalidDocumentException("File size exceeds 10 MB limit");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new InvalidDocumentException("Failed to read uploaded file content");
        }

        UUID docId = UUID.randomUUID();
        String contentType = resolveContentType(originalFilename, file.getContentType());
        String s3Key = "documents/" + docId + "/" + originalFilename;

        s3StorageService.upload(awsProperties.s3Bucket(), s3Key, contentType, bytes);

        DocumentEntity entity = new DocumentEntity();
        entity.setId(docId);
        entity.setFilename(originalFilename);
        entity.setContentType(contentType);
        entity.setFileSize(bytes.length);
        entity.setS3Bucket(awsProperties.s3Bucket());
        entity.setS3Key(s3Key);
        entity.setSummaryStatus(SummaryStatus.PENDING);

        DocumentEntity saved = repository.save(entity);
        return DocumentResponse.fromEntity(saved);
    }

    /**
     * Lists documents sorted newest-first with optional search query and summary status filter.
     */
    @Transactional(readOnly = true)
    public List<DocumentResponse> listDocuments(String query, SummaryStatus status) {
        String normalizedQuery = (query == null || query.isBlank()) ? null : query.trim();
        return repository.searchDocuments(normalizedQuery, status).stream()
                .map(DocumentResponse::fromEntity)
                .toList();
    }

    /**
     * Retrieves a single document metadata record including its AI summary.
     */
    @Transactional(readOnly = true)
    public DocumentResponse getDocument(UUID id) {
        return DocumentResponse.fromEntity(findEntityOrThrow(id));
    }

    /**
     * Downloads the raw document bytes from S3.
     */
    @Transactional(readOnly = true)
    public DownloadedDocument downloadDocument(UUID id) {
        DocumentEntity entity = findEntityOrThrow(id);
        byte[] bytes = s3StorageService.download(entity.getS3Bucket(), entity.getS3Key());
        return new DownloadedDocument(entity.getFilename(), entity.getContentType(), bytes);
    }

    /**
     * Manually invokes Bedrock summarization for an existing S3-stored document and updates RDS.
     */
    @Transactional
    public DocumentResponse summarizeNow(UUID id) {
        DocumentEntity entity = findEntityOrThrow(id);
        entity.setSummaryStatus(SummaryStatus.PROCESSING);
        entity.setErrorMessage(null);
        repository.save(entity);

        try {
            byte[] bytes = s3StorageService.download(entity.getS3Bucket(), entity.getS3Key());
            BedrockOnDemandSummarizer.SummaryOutput output = onDemandSummarizer.summarize(
                    entity.getFilename(),
                    entity.getContentType(),
                    bytes
            );
            entity.setAiSummary(output.summary());
            entity.setAiTags(output.tags());
            entity.setSummaryStatus(SummaryStatus.SUMMARIZED);
            entity.setErrorMessage(null);
        } catch (RuntimeException ex) {
            entity.setSummaryStatus(SummaryStatus.FAILED);
            entity.setErrorMessage(ex.getMessage());
            repository.save(entity);
            throw ex;
        }
        return DocumentResponse.fromEntity(repository.save(entity));
    }

    /**
     * Removes a document from both S3 storage and the RDS metadata table.
     */
    @Transactional
    public void deleteDocument(UUID id) {
        DocumentEntity entity = findEntityOrThrow(id);
        s3StorageService.delete(entity.getS3Bucket(), entity.getS3Key());
        repository.delete(entity);
    }

    private DocumentEntity findEntityOrThrow(UUID id) {
        return repository.findById(id).orElseThrow(() -> new DocumentNotFoundException(id));
    }

    private String sanitizeFilename(String rawFilename) {
        if (rawFilename == null || rawFilename.isBlank()) {
            throw new InvalidDocumentException("Filename is required");
        }
        String baseName = rawFilename.replace("\\", "/");
        int lastSlash = baseName.lastIndexOf('/');
        if (lastSlash >= 0) {
            baseName = baseName.substring(lastSlash + 1);
        }
        String cleaned = baseName.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (cleaned.isBlank()) {
            throw new InvalidDocumentException("Filename contains no valid characters");
        }
        return cleaned;
    }

    private void validateExtension(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        boolean allowed = ALLOWED_EXTENSIONS.stream().anyMatch(lower::endsWith);
        if (!allowed) {
            throw new InvalidDocumentException("Unsupported file type. Allowed: .txt, .pdf, .md, .csv, .json");
        }
    }

    private String resolveContentType(String filename, String provided) {
        if (provided != null && !provided.isBlank() && !"application/octet-stream".equalsIgnoreCase(provided)) {
            return provided;
        }
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            return "application/pdf";
        }
        if (lower.endsWith(".json")) {
            return "application/json";
        }
        if (lower.endsWith(".csv")) {
            return "text/csv";
        }
        if (lower.endsWith(".md")) {
            return "text/markdown";
        }
        return "text/plain";
    }

    public record DownloadedDocument(String filename, String contentType, byte[] bytes) {
    }
}
