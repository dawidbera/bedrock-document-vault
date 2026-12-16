package com.vault.lambda;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class JdbcDocumentRepositoryTest {

    private static final String H2_URL = "jdbc:h2:mem:vault_lambda_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1";
    private JdbcDocumentRepository repository;
    private UUID documentId;

    @BeforeEach
    void setUp() throws Exception {
        repository = new JdbcDocumentRepository(() -> DriverManager.getConnection(H2_URL, "sa", ""));
        documentId = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(H2_URL, "sa", "");
             Statement stmt = conn.createStatement()) {
            stmt.execute("DROP TABLE IF EXISTS documents");
            stmt.execute("""
                    CREATE TABLE documents (
                        id UUID PRIMARY KEY,
                        filename VARCHAR(255) NOT NULL,
                        content_type VARCHAR(128) NOT NULL,
                        file_size BIGINT NOT NULL,
                        s3_bucket VARCHAR(255) NOT NULL,
                        s3_key VARCHAR(512) NOT NULL UNIQUE,
                        ai_summary TEXT,
                        ai_tags VARCHAR(512),
                        summary_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
                        error_message TEXT,
                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                        updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                    )
                    """);
            try (PreparedStatement insert = conn.prepareStatement("""
                    INSERT INTO documents (id, filename, content_type, file_size, s3_bucket, s3_key, summary_status)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """)) {
                insert.setObject(1, documentId);
                insert.setString(2, "policy.pdf");
                insert.setString(3, "application/pdf");
                insert.setLong(4, 2048L);
                insert.setString(5, "vault-bucket");
                insert.setString(6, "uploads/policy.pdf");
                insert.setString(7, "PENDING");
                insert.executeUpdate();
            }
        }
    }

    @Test
    void updatesSummaryAndStatusInDatabase() throws Exception {
        assertEquals(1, repository.markProcessing("vault-bucket", "uploads/policy.pdf"));
        assertEquals(1, repository.updateSummary(
                "vault-bucket",
                "uploads/policy.pdf",
                new SummaryResult("First sentence. Second sentence.", "security, policy")
        ));

        try (Connection conn = DriverManager.getConnection(H2_URL, "sa", "");
             PreparedStatement query = conn.prepareStatement(
                     "SELECT ai_summary, ai_tags, summary_status, error_message FROM documents WHERE id = ?")) {
            query.setObject(1, documentId);
            try (ResultSet rs = query.executeQuery()) {
                rs.next();
                assertEquals("First sentence. Second sentence.", rs.getString("ai_summary"));
                assertEquals("security, policy", rs.getString("ai_tags"));
                assertEquals("SUMMARIZED", rs.getString("summary_status"));
                assertNull(rs.getString("error_message"));
            }
        }
    }

    @Test
    void recordsFailureMessageWhenSummarizationFails() throws Exception {
        assertEquals(1, repository.markFailed("vault-bucket", "uploads/policy.pdf", "Bedrock timeout"));

        try (Connection conn = DriverManager.getConnection(H2_URL, "sa", "");
             PreparedStatement query = conn.prepareStatement(
                     "SELECT summary_status, error_message FROM documents WHERE id = ?")) {
            query.setObject(1, documentId);
            try (ResultSet rs = query.executeQuery()) {
                rs.next();
                assertEquals("FAILED", rs.getString("summary_status"));
                assertEquals("Bedrock timeout", rs.getString("error_message"));
            }
        }
    }
}
