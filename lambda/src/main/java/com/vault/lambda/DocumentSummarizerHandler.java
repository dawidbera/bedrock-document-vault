package com.vault.lambda;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.S3Event;
import com.amazonaws.services.lambda.runtime.events.models.s3.S3EventNotification.S3EventNotificationRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * AWS Lambda handler triggered by S3 ObjectCreated events.
 * Downloads the uploaded document from S3, extracts text, invokes AWS Bedrock for a 2-sentence summary,
 * and persists the summary back into RDS via JDBC.
 */
public class DocumentSummarizerHandler implements RequestHandler<S3Event, String> {

    private static final Logger LOG = LoggerFactory.getLogger(DocumentSummarizerHandler.class);

    private final S3DocumentReader s3Reader;
    private final TextExtractor textExtractor;
    private final BedrockSummarizerService summarizerService;
    private final JdbcDocumentRepository repository;
    private final LambdaConfig config;

    /**
     * Default constructor used by the AWS Lambda Java runtime.
     */
    public DocumentSummarizerHandler() {
        this(LambdaConfig.fromEnvironment());
    }

    private DocumentSummarizerHandler(LambdaConfig config) {
        this(
                new S3DocumentReader(AwsClientFactory.createS3Client(config)),
                new TextExtractor(),
                new BedrockSummarizerService(AwsClientFactory.createBedrockClient(config), config.bedrockModelId()),
                new JdbcDocumentRepository(config),
                config
        );
    }

    /**
     * Dependency-injected constructor used in unit and integration tests.
     */
    public DocumentSummarizerHandler(
            S3DocumentReader s3Reader,
            TextExtractor textExtractor,
            BedrockSummarizerService summarizerService,
            JdbcDocumentRepository repository,
            LambdaConfig config
    ) {
        this.s3Reader = Objects.requireNonNull(s3Reader);
        this.textExtractor = Objects.requireNonNull(textExtractor);
        this.summarizerService = Objects.requireNonNull(summarizerService);
        this.repository = Objects.requireNonNull(repository);
        this.config = Objects.requireNonNull(config);
    }

    @Override
    public String handleRequest(S3Event event, Context context) {
        if (event == null || event.getRecords() == null || event.getRecords().isEmpty()) {
            LOG.warn("Received empty S3Event");
            return "No S3 records to process";
        }

        int processed = 0;
        for (S3EventNotificationRecord record : event.getRecords()) {
            String bucket = record.getS3().getBucket().getName();
            String key = S3DocumentReader.decodeS3Key(record.getS3().getObject().getKey());
            processRecord(bucket, key);
            processed++;
        }
        return "Processed " + processed + " document(s)";
    }

    void processRecord(String bucket, String key) {
        LOG.info("Starting AI summarization for s3://{}/{}", bucket, key);
        try {
            repository.markProcessing(bucket, key);
            S3DocumentReader.DocumentPayload payload = s3Reader.readObject(bucket, key);
            String text = textExtractor.extractText(
                    payload.key(),
                    payload.contentType(),
                    payload.bytes(),
                    config.maxInputChars()
            );
            SummaryResult result = summarizerService.summarize(extractFilename(key), text);
            int updated = repository.updateSummary(bucket, key, result);
            if (updated == 0) {
                LOG.warn("No RDS document row found for s3://{}/{}", bucket, key);
            } else {
                LOG.info("Saved AI summary for s3://{}/{} (tags={})", bucket, key, result.tags());
            }
        } catch (RuntimeException ex) {
            LOG.error("Failed to summarize s3://{}/{}: {}", bucket, key, ex.getMessage(), ex);
            try {
                repository.markFailed(bucket, key, ex.getMessage());
            } catch (RuntimeException dbEx) {
                LOG.error("Failed to record error status in RDS: {}", dbEx.getMessage(), dbEx);
            }
            throw ex;
        }
    }

    private String extractFilename(String key) {
        int lastSlash = key.lastIndexOf('/');
        return lastSlash >= 0 ? key.substring(lastSlash + 1) : key;
    }
}
