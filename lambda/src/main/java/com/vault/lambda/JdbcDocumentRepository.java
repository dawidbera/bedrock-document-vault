package com.vault.lambda;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Objects;

/**
 * JDBC repository that updates document AI summary columns in RDS PostgreSQL.
 */
public class JdbcDocumentRepository {

    private final ConnectionSupplier connectionSupplier;

    public JdbcDocumentRepository(LambdaConfig config) {
        this(() -> DriverManager.getConnection(config.dbJdbcUrl(), config.dbUser(), config.dbPassword()));
    }

    public JdbcDocumentRepository(ConnectionSupplier connectionSupplier) {
        this.connectionSupplier = Objects.requireNonNull(connectionSupplier, "connectionSupplier must not be null");
    }

    /**
     * Marks a document record as actively being processed by the Lambda summarizer.
     */
    public int markProcessing(String s3Bucket, String s3Key) {
        String sql = """
                UPDATE documents
                SET summary_status = 'PROCESSING',
                    error_message = NULL,
                    updated_at = CURRENT_TIMESTAMP
                WHERE s3_bucket = ? AND s3_key = ?
                """;
        return executeUpdate(sql, stmt -> {
            stmt.setString(1, s3Bucket);
            stmt.setString(2, s3Key);
        });
    }

    /**
     * Stores the generated Bedrock summary and tags on the matching RDS document row.
     */
    public int updateSummary(String s3Bucket, String s3Key, SummaryResult result) {
        String sql = """
                UPDATE documents
                SET ai_summary = ?,
                    ai_tags = ?,
                    summary_status = 'SUMMARIZED',
                    error_message = NULL,
                    updated_at = CURRENT_TIMESTAMP
                WHERE s3_bucket = ? AND s3_key = ?
                """;
        return executeUpdate(sql, stmt -> {
            stmt.setString(1, result.summary());
            stmt.setString(2, result.tags());
            stmt.setString(3, s3Bucket);
            stmt.setString(4, s3Key);
        });
    }

    /**
     * Records a failure status and truncated diagnostic message if summarization cannot complete.
     */
    public int markFailed(String s3Bucket, String s3Key, String errorMessage) {
        String truncated = errorMessage == null ? "Unknown error"
                : (errorMessage.length() > 1000 ? errorMessage.substring(0, 1000) : errorMessage);
        String sql = """
                UPDATE documents
                SET summary_status = 'FAILED',
                    error_message = ?,
                    updated_at = CURRENT_TIMESTAMP
                WHERE s3_bucket = ? AND s3_key = ?
                """;
        return executeUpdate(sql, stmt -> {
            stmt.setString(1, truncated);
            stmt.setString(2, s3Bucket);
            stmt.setString(3, s3Key);
        });
    }

    private int executeUpdate(String sql, StatementBinder binder) {
        try (Connection conn = connectionSupplier.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            binder.bind(stmt);
            return stmt.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to execute JDBC update on documents table", ex);
        }
    }

    @FunctionalInterface
    public interface ConnectionSupplier {
        Connection getConnection() throws SQLException;
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement stmt) throws SQLException;
    }
}
