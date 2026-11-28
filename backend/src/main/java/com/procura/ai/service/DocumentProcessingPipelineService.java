package com.procura.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.procura.ai.domain.DocumentExtractionResult;
import com.procura.ai.domain.DocumentProcessingJob;
import com.procura.ai.domain.DocumentStatus;
import com.procura.ai.domain.InvoiceDocument;
import com.procura.ai.domain.JobStage;
import com.procura.ai.dto.StructuredInvoiceData;
import com.procura.ai.extraction.InvoiceExtractionProvider;
import com.procura.ai.ocr.DocumentOcrProvider;
import com.procura.ai.ocr.OcrResult;
import com.procura.ai.repo.DocumentExtractionResultRepository;
import com.procura.ai.repo.DocumentProcessingJobRepository;
import com.procura.ai.repo.InvoiceDocumentRepository;
import com.procura.ai.storage.DocumentStorageService;
import com.procura.ai.validation.InvoiceDataValidationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentProcessingPipelineService {

    private final DocumentProcessingJobRepository jobRepository;
    private final InvoiceDocumentRepository documentRepository;
    private final DocumentExtractionResultRepository extractionResultRepository;
    private final DocumentStorageService storageService;
    private final DocumentOcrProvider ocrProvider;
    private final InvoiceExtractionProvider extractionProvider;
    private final InvoiceDataValidationService validationService;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final String workerId = "DOC-WORKER-" + UUID.randomUUID().toString().substring(0, 8);

    @Scheduled(fixedDelay = 3000)
    public void pollAndProcessJobs() {
        processPendingJobs(5);
    }

    public int processPendingJobs(int batchSize) {
        Instant staleThreshold = Instant.now().minus(2, ChronoUnit.MINUTES);
        List<DocumentProcessingJob> pending = jobRepository.findPendingOrStale(
            JobStage.QUEUED,
            staleThreshold,
            PageRequest.of(0, batchSize)
        );

        int processed = 0;
        for (DocumentProcessingJob job : pending) {
            boolean claimed = claimJob(job.getId());
            if (claimed) {
                executeJob(job.getId());
                processed++;
            }
        }
        return processed;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean claimJob(Long jobId) {
        return jobRepository.findById(jobId).map(job -> {
            if (job.getStage() == JobStage.COMPLETED) {
                return false;
            }
            job.setStage(JobStage.OCR_PROCESSING);
            job.setClaimedBy(workerId);
            job.setClaimedAt(Instant.now());
            job.setStartedAt(Instant.now());
            job.setUpdatedAt(Instant.now());
            jobRepository.save(job);

            InvoiceDocument doc = documentRepository.findById(job.getDocument().getId()).orElseThrow();
            doc.setStatus(DocumentStatus.OCR_PROCESSING);
            doc.setUpdatedAt(Instant.now());
            documentRepository.save(doc);

            return true;
        }).orElse(false);
    }

    public void executeJob(Long jobId) {
        DocumentProcessingJob job = jobRepository.findById(jobId).orElse(null);
        if (job == null) return;

        InvoiceDocument doc = documentRepository.findById(job.getDocument().getId()).orElseThrow();
        try {
            // 1. Retrieve document bytes from secure storage
            byte[] docBytes = storageService.retrieveDocument(doc.getStoragePath());

            // 2. Perform OCR
            OcrResult ocrResult = ocrProvider.processDocument(docBytes, doc.getContentType());
            if (!ocrResult.success()) {
                throw new IllegalStateException("OCR failed: " + ocrResult.errorMessage());
            }

            // Update state to AI extraction
            updateJobStage(job.getId(), JobStage.AI_EXTRACTION, DocumentStatus.AI_EXTRACTION);

            // 3. Perform AI Extraction
            StructuredInvoiceData extractedData = extractionProvider.extractInvoiceData(ocrResult.fullExtractedText());

            // 4. Validate Extracted Data
            InvoiceDataValidationService.ValidationReport valReport = validationService.validate(extractedData);

            // 5. Commit Extracted Results
            String extractedJson = objectMapper.writeValueAsString(extractedData);
            completeJobWithResults(job.getId(), ocrResult.fullExtractedText(), extractedJson, valReport);

        } catch (Exception ex) {
            log.error("Job {} execution failed for document {}", job.getJobUuid(), doc.getDocumentUuid(), ex);
            handleJobFailure(job.getId(), ex.getMessage());
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateJobStage(Long jobId, JobStage stage, DocumentStatus docStatus) {
        jobRepository.findById(jobId).ifPresent(job -> {
            job.setStage(stage);
            job.setUpdatedAt(Instant.now());
            jobRepository.save(job);

            InvoiceDocument doc = documentRepository.findById(job.getDocument().getId()).orElseThrow();
            doc.setStatus(docStatus);
            doc.setUpdatedAt(Instant.now());
            documentRepository.save(doc);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void completeJobWithResults(
        Long jobId,
        String rawOcrText,
        String extractedJson,
        InvoiceDataValidationService.ValidationReport valReport
    ) {
        DocumentProcessingJob job = jobRepository.findById(jobId).orElseThrow();
        InvoiceDocument doc = documentRepository.findById(job.getDocument().getId()).orElseThrow();

        job.setStage(JobStage.COMPLETED);
        job.setCompletedAt(Instant.now());
        job.setUpdatedAt(Instant.now());
        jobRepository.save(job);

        DocumentExtractionResult result = extractionResultRepository.findByDocumentId(doc.getId())
            .orElseGet(() -> DocumentExtractionResult.builder().document(doc).build());

        result.setJob(job);
        result.setRawOcrText(rawOcrText);
        result.setExtractedJson(extractedJson);
        result.setOverallConfidence(valReport.averageConfidence());
        result.setValidationStatus(valReport.overallStatus());
        result.setValidationNotes(String.join("; ", valReport.notes()));
        result.setUpdatedAt(Instant.now());
        extractionResultRepository.save(result);

        doc.setStatus(DocumentStatus.REVIEW_REQUIRED);
        doc.setUpdatedAt(Instant.now());
        documentRepository.save(doc);

        log.info("Successfully completed processing for document {}. Status: REVIEW_REQUIRED", doc.getDocumentUuid());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleJobFailure(Long jobId, String error) {
        jobRepository.findById(jobId).ifPresent(job -> {
            job.setRetryCount(job.getRetryCount() + 1);
            job.setErrorMessage(error);
            job.setUpdatedAt(Instant.now());

            InvoiceDocument doc = documentRepository.findById(job.getDocument().getId()).orElseThrow();
            if (job.getRetryCount() >= job.getMaxRetries()) {
                job.setStage(JobStage.FAILED);
                doc.setStatus(DocumentStatus.FAILED);
            } else {
                job.setStage(JobStage.QUEUED); // Back to queue for retry
                doc.setStatus(DocumentStatus.QUEUED);
            }
            doc.setUpdatedAt(Instant.now());
            documentRepository.save(doc);
            jobRepository.save(job);
        });
    }
}
