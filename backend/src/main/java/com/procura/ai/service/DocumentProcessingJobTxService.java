package com.procura.ai.service;

import com.procura.ai.domain.DocumentExtractionResult;
import com.procura.ai.domain.DocumentProcessingJob;
import com.procura.ai.domain.DocumentStatus;
import com.procura.ai.domain.InvoiceDocument;
import com.procura.ai.domain.JobStage;
import com.procura.ai.exception.StaleWorkerLeaseException;
import com.procura.ai.repo.DocumentExtractionResultRepository;
import com.procura.ai.repo.DocumentProcessingJobRepository;
import com.procura.ai.repo.InvoiceDocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring-managed transactional boundary service for document processing worker operations.
 * Kept separate from {@link DocumentProcessingPipelineService} so Spring AOP proxies enforce
 * independent short-lived transactions and no DB transaction stays open during OCR or HTTP I/O.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentProcessingJobTxService {

    public static final int MAX_RETRY_DELAY_SECONDS = 300;
    private static final int MAX_ERROR_MESSAGE_LENGTH = 2000;

    private final DocumentProcessingJobRepository jobRepository;
    private final InvoiceDocumentRepository documentRepository;
    private final DocumentExtractionResultRepository extractionResultRepository;

    public record LeaseClaim(String leaseToken, Long leaseVersion) {}

    public record JobExecutionContext(
        Long jobId,
        Long documentId,
        String documentUuid,
        String storagePath,
        String contentType
    ) {}

    @Transactional(readOnly = true)
    public List<Long> findEligibleJobIds(int batchSize) {
        return jobRepository.findEligibleJobIdsForWorker(batchSize);
    }

    @Transactional(readOnly = true)
    public Optional<JobExecutionContext> loadJobContext(Long jobId) {
        return jobRepository.findById(jobId).map(job -> {
            InvoiceDocument doc = job.getDocument();
            return new JobExecutionContext(
                job.getId(),
                doc.getId(),
                doc.getDocumentUuid(),
                doc.getStoragePath(),
                doc.getContentType()
            );
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public LeaseClaim tryClaimOrReclaimJob(Long jobId, String workerId, int leaseSeconds) {
        String newLeaseToken = UUID.randomUUID().toString();

        // 1. Try claiming as a fresh QUEUED job
        int claimedFresh = jobRepository.claimFreshJobAtomically(jobId, workerId, newLeaseToken, leaseSeconds);
        if (claimedFresh == 1) {
            DocumentProcessingJob job = jobRepository.findById(jobId).orElseThrow();
            updateDocumentStatusInTx(job.getDocument().getId(), DocumentStatus.OCR_PROCESSING);
            return new LeaseClaim(newLeaseToken, job.getLeaseVersion());
        }

        // 2. Try reclaiming as an expired stale job below maxRetries (additional retries)
        int reclaimed = jobRepository.reclaimStaleJobAtomically(jobId, workerId, newLeaseToken, leaseSeconds);
        if (reclaimed == 1) {
            DocumentProcessingJob job = jobRepository.findById(jobId).orElseThrow();
            updateDocumentStatusInTx(job.getDocument().getId(), DocumentStatus.OCR_PROCESSING);
            log.info("Stale job {} reclaimed by worker {}. leaseVersion={}", jobId, workerId, job.getLeaseVersion());
            return new LeaseClaim(newLeaseToken, job.getLeaseVersion());
        }

        // 3. Exhaust stale job atomically when retry_count >= max_retries
        int exhausted = jobRepository.exhaustStaleJobAtomically(jobId);
        if (exhausted == 1) {
            DocumentProcessingJob job = jobRepository.findById(jobId).orElseThrow();
            updateDocumentStatusInTx(job.getDocument().getId(), DocumentStatus.REVIEW_REQUIRED);
            log.warn("Job {} reached max retries and was permanently exhausted to REVIEW_REQUIRED", jobId);
        }

        return null;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void renewHeartbeat(Long jobId, String leaseToken, Long leaseVersion, int leaseSeconds) {
        int renewed = jobRepository.renewLeaseHeartbeat(jobId, leaseToken, leaseVersion, leaseSeconds);
        if (renewed != 1) {
            throw new StaleWorkerLeaseException("Failed to renew heartbeat: lease expired or ownership lost");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void transitionToAiExtraction(Long jobId, String leaseToken, Long leaseVersion) {
        int stageUpdated = jobRepository.updateStageFenced(jobId, JobStage.AI_EXTRACTION.name(), leaseToken, leaseVersion);
        if (stageUpdated != 1) {
            throw new StaleWorkerLeaseException("Lease expired or lost before AI extraction stage transition");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void persistManualReviewResultAndComplete(
        Long jobId,
        Long documentId,
        String leaseToken,
        Long leaseVersion,
        String rawOcrText,
        String validationNotes
    ) {
        int rows = jobRepository.completeJobFenced(jobId, leaseToken, leaseVersion);
        if (rows != 1) {
            throw new StaleWorkerLeaseException("Lease expired or lost. Manual completion rejected.");
        }

        saveExtractionResult(
            documentId,
            rawOcrText,
            "{}",
            BigDecimal.ZERO,
            "REQUIRES_HUMAN_REVIEW",
            validationNotes
        );
        InvoiceDocument doc = updateDocumentStatusInTx(documentId, DocumentStatus.REVIEW_REQUIRED);
        log.info("Manual review setup completed for doc {}. Status: REVIEW_REQUIRED", doc.getDocumentUuid());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void persistExtractionAndComplete(
        Long jobId,
        Long documentId,
        String leaseToken,
        Long leaseVersion,
        String rawOcrText,
        String extractedJson,
        BigDecimal confidence,
        String validationStatus,
        String validationNotes
    ) {
        int rows = jobRepository.completeJobFenced(jobId, leaseToken, leaseVersion);
        if (rows != 1) {
            throw new StaleWorkerLeaseException("Lease expired or lost. Extraction persistence rejected.");
        }

        saveExtractionResult(
            documentId,
            rawOcrText,
            extractedJson,
            confidence,
            validationStatus,
            validationNotes
        );
        InvoiceDocument doc = updateDocumentStatusInTx(documentId, DocumentStatus.REVIEW_REQUIRED);
        log.info("Extraction completed for doc {}. Status: REVIEW_REQUIRED", doc.getDocumentUuid());
    }

    /**
     * Schedules a durable retry or atomically exhausts the job if maxRetries (additional retries)
     * has been reached. Always validates lease fencing and throws StaleWorkerLeaseException on 0-row update.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleRetryScheduling(
        Long jobId,
        Long documentId,
        String leaseToken,
        Long leaseVersion,
        int delaySeconds,
        String errorMessage
    ) {
        DocumentProcessingJob job = jobRepository.findById(jobId)
            .orElseThrow(() -> new StaleWorkerLeaseException("Job no longer exists: " + jobId));

        String safeError = truncateError(errorMessage);
        if (job.getRetryCount() >= job.getMaxRetries()) {
            int failed = jobRepository.failJobFenced(jobId, leaseToken, leaseVersion, truncateError("Retry limit exhausted: " + safeError));
            if (failed != 1) {
                throw new StaleWorkerLeaseException("Lease expired or lost during retry exhaustion for job " + jobId);
            }
            updateDocumentStatusInTx(documentId, DocumentStatus.REVIEW_REQUIRED);
            log.warn("Job {} reached max retries ({}) and failed to REVIEW_REQUIRED", jobId, job.getMaxRetries());
        } else {
            int boundedDelay = Math.max(1, Math.min(delaySeconds, MAX_RETRY_DELAY_SECONDS));
            int retried = jobRepository.scheduleRetryFenced(jobId, leaseToken, leaseVersion, boundedDelay, safeError);
            if (retried != 1) {
                throw new StaleWorkerLeaseException("Lease expired or lost during retry scheduling for job " + jobId);
            }
            updateDocumentStatusInTx(documentId, DocumentStatus.QUEUED);
            log.info("Job {} scheduled for retry in {}s (retryCount={}/{})", jobId, boundedDelay, job.getRetryCount() + 1, job.getMaxRetries());
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleTerminalFailure(
        Long jobId,
        Long documentId,
        String leaseToken,
        Long leaseVersion,
        String errorMessage
    ) {
        int failed = jobRepository.failJobFenced(jobId, leaseToken, leaseVersion, truncateError(errorMessage));
        if (failed != 1) {
            throw new StaleWorkerLeaseException("Lease expired or lost during terminal failure persistence for job " + jobId);
        }
        updateDocumentStatusInTx(documentId, DocumentStatus.REVIEW_REQUIRED);
        log.warn("Job {} failed with terminal error and routed to REVIEW_REQUIRED", jobId);
    }

    private void saveExtractionResult(
        Long documentId,
        String rawOcrText,
        String extractedJson,
        BigDecimal confidence,
        String validationStatus,
        String validationNotes
    ) {
        DocumentExtractionResult result = extractionResultRepository.findByDocumentId(documentId)
            .orElseGet(() -> DocumentExtractionResult.builder()
                .document(documentRepository.getReferenceById(documentId))
                .build());
        result.setRawOcrText(rawOcrText);
        result.setExtractedJson(extractedJson);
        result.setOverallConfidence(confidence);
        result.setValidationStatus(validationStatus);
        result.setValidationNotes(validationNotes);
        result.setUpdatedAt(Instant.now());
        extractionResultRepository.save(result);
    }

    private InvoiceDocument updateDocumentStatusInTx(Long docId, DocumentStatus status) {
        InvoiceDocument doc = documentRepository.findById(docId).orElseThrow();
        doc.setStatus(status);
        doc.setUpdatedAt(Instant.now());
        return documentRepository.save(doc);
    }

    private String truncateError(String message) {
        if (message == null || message.isBlank()) {
            return "Processing failed";
        }
        return message.length() > MAX_ERROR_MESSAGE_LENGTH
            ? message.substring(0, MAX_ERROR_MESSAGE_LENGTH)
            : message;
    }
}
