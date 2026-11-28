package com.procura.ai.repo;

import com.procura.ai.domain.DocumentExtractionResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface DocumentExtractionResultRepository extends JpaRepository<DocumentExtractionResult, Long> {
    Optional<DocumentExtractionResult> findByDocumentId(Long documentId);
}
