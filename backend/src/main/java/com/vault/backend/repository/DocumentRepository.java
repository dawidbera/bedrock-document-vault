package com.vault.backend.repository;

import com.vault.backend.model.DocumentEntity;
import com.vault.backend.model.SummaryStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Spring Data JPA repository for querying and managing vault document records.
 */
public interface DocumentRepository extends JpaRepository<DocumentEntity, UUID> {

    List<DocumentEntity> findAllByOrderByCreatedAtDesc();

    List<DocumentEntity> findBySummaryStatusOrderByCreatedAtDesc(SummaryStatus status);

    @Query("""
            SELECT d FROM DocumentEntity d
            WHERE (:status IS NULL OR d.summaryStatus = :status)
              AND (
                :query IS NULL
                OR LOWER(d.filename) LIKE LOWER(CONCAT('%', :query, '%'))
                OR LOWER(COALESCE(d.aiSummary, '')) LIKE LOWER(CONCAT('%', :query, '%'))
                OR LOWER(COALESCE(d.aiTags, '')) LIKE LOWER(CONCAT('%', :query, '%'))
              )
            ORDER BY d.createdAt DESC
            """)
    List<DocumentEntity> searchDocuments(
            @Param("query") String query,
            @Param("status") SummaryStatus status
    );
}
