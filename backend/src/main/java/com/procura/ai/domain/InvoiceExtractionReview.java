package com.procura.ai.domain;

import com.procura.user.domain.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "invoice_extraction_reviews")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InvoiceExtractionReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private InvoiceDocument document;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewed_by", nullable = false)
    private User reviewedBy;

    @Column(name = "original_extracted_json", nullable = false, columnDefinition = "TEXT")
    private String originalExtractedJson;

    @Column(name = "corrected_json", nullable = false, columnDefinition = "TEXT")
    private String correctedJson;

    @Column(name = "review_action", nullable = false, length = 50)
    private String reviewAction; // DRAFT_SAVED, CONFIRMED, REJECTED, REPROCESS_REQUESTED, SUBMITTED

    @Column(name = "reviewer_notes", columnDefinition = "TEXT")
    private String reviewerNotes;

    @Column(name = "reviewed_at", nullable = false)
    @Builder.Default
    private Instant reviewedAt = Instant.now();
}
