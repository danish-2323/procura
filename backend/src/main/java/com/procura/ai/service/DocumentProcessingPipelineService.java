package com.procura.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.procura.ai.dto.StructuredInvoiceData;
import com.procura.ai.exception.ProviderTransientException;
import com.procura.ai.exception.RateLimitExceededException;
import com.procura.ai.exception.StaleWorkerLeaseException;
import com.procura.ai.exception.TerminalExtractionException;
import com.procura.ai.extraction.InvoiceExtractionProvider;
import com.procura.ai.ocr.DocumentOcrProvider;
import com.procura.ai.ocr.OcrResult;
import com.procura.ai.service.DocumentProcessingJobTxService.JobExecutionContext;
import com.procura.ai.service.DocumentProcessingJobTxService.LeaseClaim;
import com.procura.ai.storage.DocumentStorageService;
import com.procura.ai.validation.InvoiceDataValidationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Orchestrates invoice document OCR and AI extraction jobs.
 * Intentionally non-transactional: delegates all database state transitions to
 * {@link DocumentProcessingJobTxService} so transactions are short-lived and never held open
 * across document storage, OCR, or Groq HTTP requests.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentProcessingPipelineService {

    private final DocumentProcessingJobTxService txService;
    private final DocumentStorageService storageService;
    private final Optional<DocumentOcrProvider> ocrProvider;
    private final InvoiceExtractionProvider extractionProvider;
    private final InvoiceDataValidationService validationService;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final String workerId = "DOC-WORKER-" + UUID.randomUUID().toString().substring(0, 8);

    @Value("${app.ai.pipeline.lease-seconds:180}")
    private int leaseSeconds = 180;

    @Scheduled(fixedDelay = 3000)
    public void pollAndProcessJobs() {
        processPendingJobs(5);
    }

    public int processPendingJobs(int batchSize) {
        List<Long> eligibleJobIds = txService.findEligibleJobIds(batchSize);
        int processed = 0;

        for (Long jobId : eligibleJobIds) {
            LeaseClaim claim = txService.tryClaimOrReclaimJob(jobId, workerId, leaseSeconds);
            if (claim != null) {
                if (executeJobWithFencing(jobId, claim.leaseToken(), claim.leaseVersion())) {
                    processed++;
                }
            }
        }
        return processed;
    }

    public boolean executeJobWithFencing(Long jobId, String leaseToken, Long leaseVersion) {
        Optional<JobExecutionContext> ctxOpt = txService.loadJobContext(jobId);
        if (ctxOpt.isEmpty()) {
            return false;
        }
        JobExecutionContext ctx = ctxOpt.get();
        boolean isManual = "MANUAL_REVIEW".equalsIgnoreCase(extractionProvider.getProviderName());

        try {
            // Heartbeat renewal before storage & OCR I/O
            txService.renewHeartbeat(jobId, leaseToken, leaseVersion, leaseSeconds);

            DocumentOcrProvider activeOcr = ocrProvider.filter(DocumentOcrProvider::isAvailable).orElse(null);

            if (isManual && activeOcr == null) {
                log.info("Manual extraction active without OCR provider for job {}. Routing directly to REVIEW_REQUIRED for document inspection.", jobId);
                txService.persistManualReviewResultAndComplete(
                    jobId,
                    ctx.documentId(),
                    leaseToken,
                    leaseVersion,
                    null,
                    "No OCR provider configured; manual inspection of the uploaded document and manual data entry required."
                );
                return true;
            }

            if (activeOcr == null) {
                throw new TerminalExtractionException("No active OCR provider configured; cannot extract text for AI processing.");
            }

            // 1. Retrieve document bytes outside any database transaction
            byte[] docBytes = storageService.retrieveDocument(ctx.storagePath());

            // 2. Perform OCR outside any database transaction
            OcrResult ocrResult = activeOcr.processDocument(docBytes, ctx.contentType());
            if (!ocrResult.success()) {
                throw new TerminalExtractionException("OCR processing failed: " + ocrResult.errorMessage());
            }

            txService.renewHeartbeat(jobId, leaseToken, leaseVersion, leaseSeconds);

            if (isManual) {
                log.info("Manual extraction provider active for job {}. Routing to REVIEW_REQUIRED without AI validation.", jobId);
                txService.persistManualReviewResultAndComplete(
                    jobId,
                    ctx.documentId(),
                    leaseToken,
                    leaseVersion,
                    ocrResult.fullExtractedText(),
                    "Document processed via OCR; manual invoice data entry required."
                );
                return true;
            }

            // 3. Transition stage to AI_EXTRACTION (fenced)
            txService.transitionToAiExtraction(jobId, leaseToken, leaseVersion);

            // 4. Perform AI Extraction outside any database transaction
            StructuredInvoiceData extractedData = extractionProvider.extractInvoiceData(ocrResult.fullExtractedText());

            // 5. Validate Extracted Data with InvoiceDataValidationService
            InvoiceDataValidationService.ValidationReport valReport = validationService.validate(extractedData);

            // 6. Commit Extracted Results and Complete Job atomically
            String extractedJson = objectMapper.writeValueAsString(extractedData);
            txService.persistExtractionAndComplete(
                jobId,
                ctx.documentId(),
                leaseToken,
                leaseVersion,
                ocrResult.fullExtractedText(),
                extractedJson,
                valReport.averageConfidence(),
                valReport.overallStatus(),
                String.join("; ", valReport.notes())
            );
            return true;

        } catch (RateLimitExceededException rateLimitEx) {
            log.warn("Rate limit encountered for job {}. Scheduling retry after {}s", jobId, rateLimitEx.getRetryAfterSeconds());
            return safeHandleRetry(jobId, ctx.documentId(), leaseToken, leaseVersion, rateLimitEx.getRetryAfterSeconds(), rateLimitEx.getMessage());
        } catch (ProviderTransientException transEx) {
            log.warn("Transient failure for job {}: {}. Scheduling retry after 10s", jobId, transEx.getMessage());
            return safeHandleRetry(jobId, ctx.documentId(), leaseToken, leaseVersion, 10, transEx.getMessage());
        } catch (TerminalExtractionException termEx) {
            log.error("Terminal extraction error for job {}: {}. Routing to manual review.", jobId, termEx.getMessage());
            return safeHandleTerminalFailure(jobId, ctx.documentId(), leaseToken, leaseVersion, termEx.getMessage());
        } catch (StaleWorkerLeaseException staleEx) {
            log.warn("Worker {} lost lease ownership for job {}: {}. Aborting without mutation.", workerId, jobId, staleEx.getMessage());
            return false;
        } catch (Exception ex) {
            log.error("Unexpected error for job {}: {}. Routing to manual review.", jobId, ex.getMessage());
            return safeHandleTerminalFailure(jobId, ctx.documentId(), leaseToken, leaseVersion, ex.getMessage());
        }
    }

    private boolean safeHandleRetry(
        Long jobId,
        Long documentId,
        String leaseToken,
        Long leaseVersion,
        int delaySeconds,
        String errorMessage
    ) {
        try {
            txService.handleRetryScheduling(jobId, documentId, leaseToken, leaseVersion, delaySeconds, errorMessage);
            return true;
        } catch (StaleWorkerLeaseException staleEx) {
            log.warn("Worker {} lost lease ownership while scheduling retry for job {}: {}", workerId, jobId, staleEx.getMessage());
            return false;
        }
    }

    private boolean safeHandleTerminalFailure(
        Long jobId,
        Long documentId,
        String leaseToken,
        Long leaseVersion,
        String errorMessage
    ) {
        try {
            txService.handleTerminalFailure(jobId, documentId, leaseToken, leaseVersion, errorMessage);
            return true;
        } catch (StaleWorkerLeaseException staleEx) {
            log.warn("Worker {} lost lease ownership while persisting terminal failure for job {}: {}", workerId, jobId, staleEx.getMessage());
            return false;
        }
    }
}
