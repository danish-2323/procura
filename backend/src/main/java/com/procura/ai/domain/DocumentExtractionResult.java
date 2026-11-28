package com.procura.ai.domain;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "document_extraction_results")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DocumentExtractionResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false, unique = true)
    private InvoiceDocument document;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_id")
    private DocumentProcessingJob job;

    @Column(name = "raw_ocr_text", columnDefinition = "TEXT")
    private String rawOcrText;

    @Column(name = "extracted_json", nullable = false, columnDefinition = "TEXT")
    private String extractedJson;

    @Column(name = "overall_confidence", nullable = false, precision = 5, scale = 4)
    @Builder.Default
    private BigDecimal overallConfidence = BigDecimal.ZERO;

    @Column(name = "validation_status", nullable = false, length = 50)
    @Builder.Default
    private String validationStatus = "REQUIRES_HUMAN_REVIEW"; // VALID, WARNING, ERROR, REQUIRES_HUMAN_REVIEW

    @Column(name = "validation_notes", columnDefinition = "TEXT")
    private String validationNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
