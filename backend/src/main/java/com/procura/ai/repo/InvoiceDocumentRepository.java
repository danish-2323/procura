package com.procura.ai.repo;

import com.procura.ai.domain.DocumentStatus;
import com.procura.ai.domain.InvoiceDocument;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface InvoiceDocumentRepository extends JpaRepository<InvoiceDocument, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM InvoiceDocument d WHERE d.id = :id")
    Optional<InvoiceDocument> findByIdForUpdate(@Param("id") Long id);

    Optional<InvoiceDocument> findByDocumentUuid(String documentUuid);

    Optional<InvoiceDocument> findBySha256Hash(String sha256Hash);

    Page<InvoiceDocument> findBySupplierId(Long supplierId, Pageable pageable);

    @Query("SELECT d FROM InvoiceDocument d WHERE (:supplierId IS NULL OR d.supplier.id = :supplierId) AND (:status IS NULL OR d.status = :status)")
    Page<InvoiceDocument> searchDocuments(
        @Param("supplierId") Long supplierId,
        @Param("status") DocumentStatus status,
        Pageable pageable
    );
}
