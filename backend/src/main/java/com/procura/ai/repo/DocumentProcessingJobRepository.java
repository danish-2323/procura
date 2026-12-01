package com.procura.ai.repo;

import com.procura.ai.domain.DocumentProcessingJob;
import com.procura.ai.domain.JobStage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentProcessingJobRepository extends JpaRepository<DocumentProcessingJob, Long>, DocumentProcessingJobRepositoryCustom {

    Optional<DocumentProcessingJob> findByJobUuid(String jobUuid);

    Optional<DocumentProcessingJob> findByDocumentId(Long documentId);

    long countByDocumentIdAndStageIn(Long documentId, Collection<JobStage> stages);

    @Query("""
        SELECT COUNT(j) > 0 FROM DocumentProcessingJob j
        WHERE j.document.id = :documentId
          AND j.stage IN ('QUEUED', 'OCR_PROCESSING', 'AI_EXTRACTION')
        """)
    boolean existsActiveJobForDocument(@Param("documentId") Long documentId);

    @Query("SELECT j FROM DocumentProcessingJob j JOIN FETCH j.document WHERE j.stage = :stage OR (j.stage = 'OCR_PROCESSING' AND j.claimedAt < :staleThreshold) ORDER BY j.createdAt ASC")
    List<DocumentProcessingJob> findPendingOrStale(
        @Param("stage") JobStage stage,
        @Param("staleThreshold") Instant staleThreshold,
        Pageable pageable
    );

    @Query(value = """
        SELECT id FROM document_processing_jobs
        WHERE (stage = 'QUEUED' AND next_attempt_at <= clock_timestamp() AND lease_token IS NULL)
           OR (stage IN ('OCR_PROCESSING', 'AI_EXTRACTION') AND (lease_expires_at IS NULL OR lease_expires_at < clock_timestamp()))
        ORDER BY created_at ASC
        LIMIT :limit
        """, nativeQuery = true)
    List<Long> findEligibleJobIdsForWorker(@Param("limit") int limit);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE document_processing_jobs
        SET stage = 'FAILED',
            error_message = 'Job retry limit exhausted during stale recovery',
            claimed_by = NULL,
            claimed_at = NULL,
            lease_token = NULL,
            lease_expires_at = NULL,
            completed_at = clock_timestamp(),
            updated_at = clock_timestamp()
        WHERE id = :jobId
          AND stage IN ('OCR_PROCESSING', 'AI_EXTRACTION')
          AND (lease_expires_at IS NULL OR lease_expires_at < clock_timestamp())
          AND retry_count >= max_retries
        """, nativeQuery = true)
    int exhaustStaleJobAtomically(@Param("jobId") Long jobId);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE document_processing_jobs
        SET stage = :targetStage,
            updated_at = clock_timestamp()
        WHERE id = :jobId
          AND lease_token = :leaseToken
          AND lease_version = :leaseVersion
          AND lease_expires_at > clock_timestamp()
        """, nativeQuery = true)
    int updateStageFenced(
        @Param("jobId") Long jobId,
        @Param("targetStage") String targetStage,
        @Param("leaseToken") String leaseToken,
        @Param("leaseVersion") Long leaseVersion
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE document_processing_jobs
        SET stage = 'COMPLETED',
            completed_at = clock_timestamp(),
            claimed_by = NULL,
            claimed_at = NULL,
            lease_token = NULL,
            lease_expires_at = NULL,
            updated_at = clock_timestamp()
        WHERE id = :jobId
          AND lease_token = :leaseToken
          AND lease_version = :leaseVersion
          AND lease_expires_at > clock_timestamp()
        """, nativeQuery = true)
    int completeJobFenced(
        @Param("jobId") Long jobId,
        @Param("leaseToken") String leaseToken,
        @Param("leaseVersion") Long leaseVersion
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE document_processing_jobs
        SET stage = 'FAILED',
            error_message = :errorMessage,
            claimed_by = NULL,
            claimed_at = NULL,
            lease_token = NULL,
            lease_expires_at = NULL,
            completed_at = clock_timestamp(),
            updated_at = clock_timestamp()
        WHERE id = :jobId
          AND lease_token = :leaseToken
          AND lease_version = :leaseVersion
          AND lease_expires_at > clock_timestamp()
        """, nativeQuery = true)
    int failJobFenced(
        @Param("jobId") Long jobId,
        @Param("leaseToken") String leaseToken,
        @Param("leaseVersion") Long leaseVersion,
        @Param("errorMessage") String errorMessage
    );
}
