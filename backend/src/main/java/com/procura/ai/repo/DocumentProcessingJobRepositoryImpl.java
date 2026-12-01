package com.procura.ai.repo;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.function.Consumer;

/**
 * Custom repository implementation for native lease and retry scheduling updates.
 * Executes PostgreSQL clock_timestamp() + make_interval(secs => ...) on PostgreSQL,
 * while isolating H2-only syntax for in-memory service tests that run under H2.
 */
@Repository
public class DocumentProcessingJobRepositoryImpl implements DocumentProcessingJobRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    private final boolean isH2Database;

    public DocumentProcessingJobRepositoryImpl(DataSource dataSource) {
        this.isH2Database = detectH2(dataSource);
    }

    private static boolean detectH2(DataSource dataSource) {
        try (Connection conn = dataSource.getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            return product != null && product.toLowerCase().contains("h2");
        } catch (Exception ex) {
            return false;
        }
    }

    private String intervalExpr(String paramName) {
        return isH2Database
            ? "DATEADD('SECOND', :" + paramName + ", clock_timestamp())"
            : "clock_timestamp() + make_interval(secs => :" + paramName + ")";
    }

    private int executeNativeUpdate(String sql, Consumer<Query> binder) {
        entityManager.flush();
        Query query = entityManager.createNativeQuery(sql);
        binder.accept(query);
        int updated = query.executeUpdate();
        entityManager.clear();
        return updated;
    }

    @Override
    @Transactional
    public int claimFreshJobAtomically(Long jobId, String workerId, String newLeaseToken, int leaseSeconds) {
        String sql = """
            UPDATE document_processing_jobs
            SET stage = 'OCR_PROCESSING',
                claimed_by = :workerId,
                claimed_at = clock_timestamp(),
                started_at = COALESCE(started_at, clock_timestamp()),
                lease_token = :newLeaseToken,
                lease_version = lease_version + 1,
                lease_expires_at = %s,
                updated_at = clock_timestamp()
            WHERE id = :jobId
              AND stage = 'QUEUED'
              AND next_attempt_at <= clock_timestamp()
              AND lease_token IS NULL
            """.formatted(intervalExpr("leaseSeconds"));

        return executeNativeUpdate(sql, q -> q
            .setParameter("jobId", jobId)
            .setParameter("workerId", workerId)
            .setParameter("newLeaseToken", newLeaseToken)
            .setParameter("leaseSeconds", leaseSeconds));
    }

    @Override
    @Transactional
    public int reclaimStaleJobAtomically(Long jobId, String workerId, String newLeaseToken, int leaseSeconds) {
        String sql = """
            UPDATE document_processing_jobs
            SET stage = 'OCR_PROCESSING',
                claimed_by = :workerId,
                claimed_at = clock_timestamp(),
                started_at = COALESCE(started_at, clock_timestamp()),
                lease_token = :newLeaseToken,
                lease_version = lease_version + 1,
                lease_expires_at = %s,
                retry_count = retry_count + 1,
                updated_at = clock_timestamp()
            WHERE id = :jobId
              AND stage IN ('OCR_PROCESSING', 'AI_EXTRACTION')
              AND (lease_expires_at IS NULL OR lease_expires_at < clock_timestamp())
              AND retry_count < max_retries
            """.formatted(intervalExpr("leaseSeconds"));

        return executeNativeUpdate(sql, q -> q
            .setParameter("jobId", jobId)
            .setParameter("workerId", workerId)
            .setParameter("newLeaseToken", newLeaseToken)
            .setParameter("leaseSeconds", leaseSeconds));
    }

    @Override
    @Transactional
    public int renewLeaseHeartbeat(Long jobId, String leaseToken, Long leaseVersion, int leaseSeconds) {
        String sql = """
            UPDATE document_processing_jobs
            SET lease_expires_at = %s,
                updated_at = clock_timestamp()
            WHERE id = :jobId
              AND lease_token = :leaseToken
              AND lease_version = :leaseVersion
              AND lease_expires_at > clock_timestamp()
            """.formatted(intervalExpr("leaseSeconds"));

        return executeNativeUpdate(sql, q -> q
            .setParameter("jobId", jobId)
            .setParameter("leaseToken", leaseToken)
            .setParameter("leaseVersion", leaseVersion)
            .setParameter("leaseSeconds", leaseSeconds));
    }

    @Override
    @Transactional
    public int scheduleRetryFenced(Long jobId, String leaseToken, Long leaseVersion, int delaySeconds, String errorMessage) {
        String sql = """
            UPDATE document_processing_jobs
            SET stage = 'QUEUED',
                next_attempt_at = %s,
                retry_count = retry_count + 1,
                error_message = :errorMessage,
                claimed_by = NULL,
                claimed_at = NULL,
                lease_token = NULL,
                lease_expires_at = NULL,
                updated_at = clock_timestamp()
            WHERE id = :jobId
              AND lease_token = :leaseToken
              AND lease_version = :leaseVersion
              AND lease_expires_at > clock_timestamp()
              AND retry_count < max_retries
            """.formatted(intervalExpr("delaySeconds"));

        return executeNativeUpdate(sql, q -> q
            .setParameter("jobId", jobId)
            .setParameter("leaseToken", leaseToken)
            .setParameter("leaseVersion", leaseVersion)
            .setParameter("delaySeconds", delaySeconds)
            .setParameter("errorMessage", errorMessage));
    }
}
