package com.procura.ai.service;

import com.procura.ai.domain.DocumentProcessingJob;
import com.procura.ai.domain.DocumentStatus;
import com.procura.ai.domain.InvoiceDocument;
import com.procura.ai.domain.JobStage;
import com.procura.ai.dto.ExtractedField;
import com.procura.ai.dto.ExtractedLineItem;
import com.procura.ai.dto.StructuredInvoiceData;
import com.procura.ai.exception.ProviderTransientException;
import com.procura.ai.exception.RateLimitExceededException;
import com.procura.ai.exception.StaleWorkerLeaseException;
import com.procura.ai.exception.TerminalExtractionException;
import com.procura.ai.extraction.InvoiceExtractionProvider;
import com.procura.ai.extraction.ManualReviewInvoiceExtractionProvider;
import com.procura.ai.ocr.DocumentOcrProvider;
import com.procura.ai.ocr.OcrResult;
import com.procura.ai.repo.DocumentExtractionResultRepository;
import com.procura.ai.repo.DocumentProcessingJobRepository;
import com.procura.ai.repo.InvoiceDocumentRepository;
import com.procura.ai.storage.DocumentStorageService;
import com.procura.ai.validation.InvoiceDataValidationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentProcessingPipelineServiceTest {

    @Mock
    private DocumentProcessingJobRepository jobRepository;
    @Mock
    private InvoiceDocumentRepository documentRepository;
    @Mock
    private DocumentExtractionResultRepository extractionResultRepository;
    @Mock
    private DocumentStorageService storageService;
    @Mock
    private DocumentOcrProvider ocrProvider;
    @Mock
    private InvoiceExtractionProvider groqProvider;

    private DocumentProcessingJobTxService txService;
    private final InvoiceDataValidationService validationService = new InvoiceDataValidationService();
    private final ManualReviewInvoiceExtractionProvider manualProvider = new ManualReviewInvoiceExtractionProvider();

    @BeforeEach
    void setUp() {
        txService = new DocumentProcessingJobTxService(jobRepository, documentRepository, extractionResultRepository);
        lenient().when(documentRepository.save(any(InvoiceDocument.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private InvoiceDocument sampleDoc() {
        return InvoiceDocument.builder()
            .id(100L)
            .documentUuid("DOC-100")
            .storagePath("test/doc.pdf")
            .contentType("application/pdf")
            .status(DocumentStatus.OCR_PROCESSING)
            .build();
    }

    private DocumentProcessingJob sampleJob(InvoiceDocument doc, int retryCount, int maxRetries) {
        return DocumentProcessingJob.builder()
            .id(200L)
            .document(doc)
            .stage(JobStage.OCR_PROCESSING)
            .leaseToken("token-123")
            .leaseVersion(1L)
            .retryCount(retryCount)
            .maxRetries(maxRetries)
            .build();
    }

    @Test
    @DisplayName("Manual extraction with OCR routes to REVIEW_REQUIRED without invoking AI validation")
    void shouldRouteManualExtractionWithOcrToReviewRequired() {
        InvoiceDataValidationService spyValidation = spy(validationService);
        DocumentProcessingPipelineService pipelineService = new DocumentProcessingPipelineService(
            txService, storageService, Optional.of(ocrProvider), manualProvider, spyValidation
        );

        InvoiceDocument doc = sampleDoc();
        DocumentProcessingJob job = sampleJob(doc, 0, 3);

        when(ocrProvider.isAvailable()).thenReturn(true);
        when(jobRepository.findById(200L)).thenReturn(Optional.of(job));
        when(documentRepository.findById(100L)).thenReturn(Optional.of(doc));
        when(documentRepository.getReferenceById(100L)).thenReturn(doc);
        when(storageService.retrieveDocument("test/doc.pdf")).thenReturn(new byte[]{1, 2, 3});
        when(ocrProvider.processDocument(any(), any())).thenReturn(
            new OcrResult(true, "DEV_MOCK_OCR", "Tax Invoice Sample", List.of(), BigDecimal.ONE, null)
        );
        when(jobRepository.renewLeaseHeartbeat(200L, "token-123", 1L, 180)).thenReturn(1);
        when(jobRepository.completeJobFenced(200L, "token-123", 1L)).thenReturn(1);
        when(extractionResultRepository.findByDocumentId(100L)).thenReturn(Optional.empty());

        boolean ok = pipelineService.executeJobWithFencing(200L, "token-123", 1L);

        assertThat(ok).isTrue();
        verifyNoInteractions(spyValidation);
        verify(extractionResultRepository).save(argThat(res ->
            "{}".equals(res.getExtractedJson()) &&
            "REQUIRES_HUMAN_REVIEW".equals(res.getValidationStatus()) &&
            "Tax Invoice Sample".equals(res.getRawOcrText())
        ));
        verify(documentRepository).save(argThat(d -> d.getStatus() == DocumentStatus.REVIEW_REQUIRED));
    }

    @Test
    @DisplayName("Manual extraction without OCR does NOT fabricate OCR text and routes to REVIEW_REQUIRED")
    void shouldRouteManualExtractionWithoutOcrDirectlyToReviewRequired() {
        DocumentProcessingPipelineService pipelineService = new DocumentProcessingPipelineService(
            txService, storageService, Optional.empty(), manualProvider, validationService
        );

        InvoiceDocument doc = sampleDoc();
        DocumentProcessingJob job = sampleJob(doc, 0, 3);

        when(jobRepository.findById(200L)).thenReturn(Optional.of(job));
        when(documentRepository.findById(100L)).thenReturn(Optional.of(doc));
        when(documentRepository.getReferenceById(100L)).thenReturn(doc);
        when(jobRepository.renewLeaseHeartbeat(200L, "token-123", 1L, 180)).thenReturn(1);
        when(jobRepository.completeJobFenced(200L, "token-123", 1L)).thenReturn(1);
        when(extractionResultRepository.findByDocumentId(100L)).thenReturn(Optional.empty());

        boolean ok = pipelineService.executeJobWithFencing(200L, "token-123", 1L);

        assertThat(ok).isTrue();
        verifyNoInteractions(storageService);
        verify(extractionResultRepository).save(argThat(res ->
            res.getRawOcrText() == null &&
            "{}".equals(res.getExtractedJson()) &&
            "REQUIRES_HUMAN_REVIEW".equals(res.getValidationStatus())
        ));
        verify(documentRepository).save(argThat(d -> d.getStatus() == DocumentStatus.REVIEW_REQUIRED));
    }

    @Test
    @DisplayName("Groq extraction pipeline validates output and completes atomically to REVIEW_REQUIRED")
    void shouldCompleteGroqExtractionAtomically() {
        DocumentProcessingPipelineService pipelineService = new DocumentProcessingPipelineService(
            txService, storageService, Optional.of(ocrProvider), groqProvider, validationService
        );

        InvoiceDocument doc = sampleDoc();
        DocumentProcessingJob job = sampleJob(doc, 0, 3);

        StructuredInvoiceData data = new StructuredInvoiceData(
            ExtractedField.of("Acme Corp", 0.95, 1, ""),
            ExtractedField.of("29ABCDE1234F1Z5", 0.95, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            ExtractedField.of("INV-42", 0.95, 1, ""),
            ExtractedField.of(LocalDate.of(2026, 3, 31), 0.95, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            ExtractedField.of("INR", 0.95, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            List.of(new ExtractedLineItem(
                ExtractedField.of("Widget", 0.95, 1, ""),
                ExtractedField.of(null, 0.90, 1, ""),
                ExtractedField.of(null, 0.90, 1, ""),
                ExtractedField.of(BigDecimal.ONE, 0.95, 1, ""),
                ExtractedField.of(null, 0.90, 1, ""),
                ExtractedField.of(new BigDecimal("100.00"), 0.95, 1, ""),
                ExtractedField.of(null, 0.90, 1, ""),
                ExtractedField.of(new BigDecimal("100.00"), 0.95, 1, ""),
                ExtractedField.of(new BigDecimal("18.00"), 0.90, 1, ""),
                ExtractedField.of(new BigDecimal("9.00"), 0.90, 1, ""),
                ExtractedField.of(new BigDecimal("9.00"), 0.90, 1, ""),
                ExtractedField.of(BigDecimal.ZERO, 0.90, 1, ""),
                ExtractedField.of(new BigDecimal("118.00"), 0.95, 1, "")
            )),
            ExtractedField.of(new BigDecimal("100.00"), 0.95, 1, ""),
            ExtractedField.of(new BigDecimal("18.00"), 0.95, 1, ""),
            ExtractedField.of(new BigDecimal("118.00"), 0.95, 1, ""),
            ExtractedField.of(null, 0.80, 1, ""),
            ExtractedField.of(null, 0.90, 1, "")
        );

        when(ocrProvider.isAvailable()).thenReturn(true);
        when(groqProvider.getProviderName()).thenReturn("GROQ_AI");
        when(jobRepository.findById(200L)).thenReturn(Optional.of(job));
        when(documentRepository.findById(100L)).thenReturn(Optional.of(doc));
        when(documentRepository.getReferenceById(100L)).thenReturn(doc);
        when(storageService.retrieveDocument("test/doc.pdf")).thenReturn(new byte[]{1, 2, 3});
        when(ocrProvider.processDocument(any(), any())).thenReturn(
            new OcrResult(true, "OCR", "Invoice INV-42", List.of(), BigDecimal.ONE, null)
        );
        when(jobRepository.renewLeaseHeartbeat(200L, "token-123", 1L, 180)).thenReturn(1);
        when(jobRepository.updateStageFenced(200L, JobStage.AI_EXTRACTION.name(), "token-123", 1L)).thenReturn(1);
        when(groqProvider.extractInvoiceData("Invoice INV-42")).thenReturn(data);
        when(jobRepository.completeJobFenced(200L, "token-123", 1L)).thenReturn(1);
        when(extractionResultRepository.findByDocumentId(100L)).thenReturn(Optional.empty());

        boolean ok = pipelineService.executeJobWithFencing(200L, "token-123", 1L);

        assertThat(ok).isTrue();
        verify(extractionResultRepository).save(argThat(res ->
            "VALID".equals(res.getValidationStatus()) && res.getExtractedJson().contains("INV-42")
        ));
        verify(documentRepository).save(argThat(d -> d.getStatus() == DocumentStatus.REVIEW_REQUIRED));
    }

    @Test
    @DisplayName("429 RateLimit schedules durable retry when retryCount < maxRetries")
    void shouldScheduleRetryWhenBelowMaxRetries() {
        DocumentProcessingPipelineService pipelineService = new DocumentProcessingPipelineService(
            txService, storageService, Optional.of(ocrProvider), groqProvider, validationService
        );

        InvoiceDocument doc = sampleDoc();
        DocumentProcessingJob jobBelowLimit = sampleJob(doc, 2, 3); // 2 < 3 -> 3rd retry allowed

        when(ocrProvider.isAvailable()).thenReturn(true);
        when(groqProvider.getProviderName()).thenReturn("GROQ_AI");
        when(jobRepository.findById(200L)).thenReturn(Optional.of(jobBelowLimit));
        when(documentRepository.findById(100L)).thenReturn(Optional.of(doc));
        when(storageService.retrieveDocument("test/doc.pdf")).thenReturn(new byte[]{1});
        when(ocrProvider.processDocument(any(), any())).thenReturn(new OcrResult(true, "OCR", "text", List.of(), BigDecimal.ONE, null));
        when(jobRepository.renewLeaseHeartbeat(200L, "token-123", 1L, 180)).thenReturn(1);
        when(jobRepository.updateStageFenced(200L, JobStage.AI_EXTRACTION.name(), "token-123", 1L)).thenReturn(1);
        when(groqProvider.extractInvoiceData("text")).thenThrow(new RateLimitExceededException("Rate limit", 600));
        when(jobRepository.scheduleRetryFenced(200L, "token-123", 1L, 300, "Rate limit")).thenReturn(1);

        boolean ok = pipelineService.executeJobWithFencing(200L, "token-123", 1L);

        assertThat(ok).isTrue();
        verify(jobRepository).scheduleRetryFenced(200L, "token-123", 1L, 300, "Rate limit");
        verify(documentRepository).save(argThat(d -> d.getStatus() == DocumentStatus.QUEUED));
    }

    @Test
    @DisplayName("429 RateLimit exhausts atomically to FAILED + REVIEW_REQUIRED when retryCount >= maxRetries")
    void shouldExhaustWhenAtMaxRetries() {
        DocumentProcessingPipelineService pipelineService = new DocumentProcessingPipelineService(
            txService, storageService, Optional.of(ocrProvider), groqProvider, validationService
        );

        InvoiceDocument doc = sampleDoc();
        DocumentProcessingJob jobAtLimit = sampleJob(doc, 3, 3);

        when(ocrProvider.isAvailable()).thenReturn(true);
        when(groqProvider.getProviderName()).thenReturn("GROQ_AI");
        when(jobRepository.findById(200L)).thenReturn(Optional.of(jobAtLimit));
        when(documentRepository.findById(100L)).thenReturn(Optional.of(doc));
        when(storageService.retrieveDocument("test/doc.pdf")).thenReturn(new byte[]{1});
        when(ocrProvider.processDocument(any(), any())).thenReturn(new OcrResult(true, "OCR", "text", List.of(), BigDecimal.ONE, null));
        when(jobRepository.renewLeaseHeartbeat(200L, "token-123", 1L, 180)).thenReturn(1);
        when(jobRepository.updateStageFenced(200L, JobStage.AI_EXTRACTION.name(), "token-123", 1L)).thenReturn(1);
        when(groqProvider.extractInvoiceData("text")).thenThrow(new RateLimitExceededException("Rate limit", 15));
        when(jobRepository.failJobFenced(eq(200L), eq("token-123"), eq(1L), contains("Retry limit exhausted"))).thenReturn(1);

        boolean exhaustedOk = pipelineService.executeJobWithFencing(200L, "token-123", 1L);

        assertThat(exhaustedOk).isTrue();
        verify(jobRepository, never()).scheduleRetryFenced(anyLong(), anyString(), anyLong(), anyInt(), anyString());
        verify(documentRepository).save(argThat(d -> d.getStatus() == DocumentStatus.REVIEW_REQUIRED));
    }

    @Test
    @DisplayName("Zero-row fenced mutation throws StaleWorkerLeaseException and aborts without document mutation")
    void shouldThrowStaleWorkerLeaseExceptionOnZeroRowUpdates() {
        InvoiceDocument doc = sampleDoc();
        DocumentProcessingJob job = sampleJob(doc, 0, 3);

        when(jobRepository.renewLeaseHeartbeat(200L, "token-123", 1L, 180)).thenReturn(0);
        assertThatThrownBy(() -> txService.renewHeartbeat(200L, "token-123", 1L, 180))
            .isInstanceOf(StaleWorkerLeaseException.class);

        when(jobRepository.findById(200L)).thenReturn(Optional.of(job));
        when(jobRepository.scheduleRetryFenced(200L, "token-123", 1L, 10, "err")).thenReturn(0);
        assertThatThrownBy(() -> txService.handleRetryScheduling(200L, 100L, "token-123", 1L, 10, "err"))
            .isInstanceOf(StaleWorkerLeaseException.class);
        verify(documentRepository, never()).save(any());

        when(jobRepository.failJobFenced(200L, "token-123", 1L, "term")).thenReturn(0);
        assertThatThrownBy(() -> txService.handleTerminalFailure(200L, 100L, "token-123", 1L, "term"))
            .isInstanceOf(StaleWorkerLeaseException.class);
        verify(documentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Pipeline aborts without document mutation when stale lease detected during retry/terminal handling")
    void shouldAbortCleanlyWhenStaleDuringFailureHandling() {
        DocumentProcessingPipelineService pipelineService = new DocumentProcessingPipelineService(
            txService, storageService, Optional.of(ocrProvider), groqProvider, validationService
        );

        InvoiceDocument doc = sampleDoc();
        DocumentProcessingJob job = sampleJob(doc, 0, 3);

        when(ocrProvider.isAvailable()).thenReturn(true);
        when(groqProvider.getProviderName()).thenReturn("GROQ_AI");
        when(jobRepository.findById(200L)).thenReturn(Optional.of(job));
        when(storageService.retrieveDocument("test/doc.pdf")).thenReturn(new byte[]{1});
        when(ocrProvider.processDocument(any(), any())).thenReturn(new OcrResult(true, "OCR", "text", List.of(), BigDecimal.ONE, null));
        when(jobRepository.renewLeaseHeartbeat(200L, "token-123", 1L, 180)).thenReturn(1);
        when(jobRepository.updateStageFenced(200L, JobStage.AI_EXTRACTION.name(), "token-123", 1L)).thenReturn(1);
        doThrow(new ProviderTransientException("503")).when(groqProvider).extractInvoiceData("text");
        when(jobRepository.scheduleRetryFenced(200L, "token-123", 1L, 10, "503")).thenReturn(0);

        boolean ok = pipelineService.executeJobWithFencing(200L, "token-123", 1L);
        assertThat(ok).isFalse();
        verify(documentRepository, never()).save(any());

        doThrow(new TerminalExtractionException("401")).when(groqProvider).extractInvoiceData("text");
        when(jobRepository.failJobFenced(200L, "token-123", 1L, "401")).thenReturn(0);

        boolean termOk = pipelineService.executeJobWithFencing(200L, "token-123", 1L);
        assertThat(termOk).isFalse();
        verify(documentRepository, never()).save(any());
    }
}
