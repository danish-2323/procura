package com.procura.supplier.repo;

import com.procura.supplier.domain.DocumentVerificationStatus;
import com.procura.supplier.domain.SupplierDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface SupplierDocumentRepository extends JpaRepository<SupplierDocument, Long> {

    List<SupplierDocument> findBySupplierId(Long supplierId);

    @Query("""
        SELECT sd FROM SupplierDocument sd
        WHERE sd.expiresOn < :currentDate
          AND sd.verificationStatus != :expiredStatus
    """)
    List<SupplierDocument> findExpiredDocuments(
            @Param("currentDate") LocalDate currentDate,
            @Param("expiredStatus") DocumentVerificationStatus expiredStatus
    );
}
