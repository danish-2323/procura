package com.procura.invoice.repo;

import com.procura.invoice.domain.Invoice;
import com.procura.invoice.domain.InvoiceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    Optional<Invoice> findBySupplierIdAndInvoiceNumber(Long supplierId, String invoiceNumber);
    List<Invoice> findBySupplierId(Long supplierId);
    List<Invoice> findByPurchaseOrderId(Long purchaseOrderId);
    List<Invoice> findByStatus(InvoiceStatus status);

    @Query("SELECT i FROM Invoice i WHERE i.supplier.id = :supplierId AND UPPER(TRIM(i.invoiceNumber)) = UPPER(TRIM(:invoiceNumber))")
    Optional<Invoice> findDuplicateNormalized(@Param("supplierId") Long supplierId, @Param("invoiceNumber") String invoiceNumber);

    @Query("SELECT i FROM Invoice i WHERE i.supplier.id = :supplierId AND i.createdAt >= :since")
    List<Invoice> findRecentBySupplier(@Param("supplierId") Long supplierId, @Param("since") Instant since);
}
