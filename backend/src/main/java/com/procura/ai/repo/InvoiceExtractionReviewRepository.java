package com.procura.ai.repo;

import com.procura.ai.domain.InvoiceExtractionReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InvoiceExtractionReviewRepository extends JpaRepository<InvoiceExtractionReview, Long> {
    List<InvoiceExtractionReview> findByDocumentIdOrderByReviewedAtDesc(Long documentId);
}
