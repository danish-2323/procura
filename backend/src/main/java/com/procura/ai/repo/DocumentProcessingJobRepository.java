package com.procura.ai.repo;

import com.procura.ai.domain.DocumentProcessingJob;
import com.procura.ai.domain.JobStage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentProcessingJobRepository extends JpaRepository<DocumentProcessingJob, Long> {

    Optional<DocumentProcessingJob> findByJobUuid(String jobUuid);

    Optional<DocumentProcessingJob> findByDocumentId(Long documentId);

    @Query("SELECT j FROM DocumentProcessingJob j JOIN FETCH j.document WHERE j.stage = :stage OR (j.stage = 'OCR_PROCESSING' AND j.claimedAt < :staleThreshold) ORDER BY j.createdAt ASC")
    List<DocumentProcessingJob> findPendingOrStale(
        @Param("stage") JobStage stage,
        @Param("staleThreshold") Instant staleThreshold,
        Pageable pageable
    );
}
