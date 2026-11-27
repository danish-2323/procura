package com.procura.invoice.repo;

import com.procura.invoice.domain.InvoiceMatchDiscrepancy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InvoiceMatchDiscrepancyRepository extends JpaRepository<InvoiceMatchDiscrepancy, Long> {
    List<InvoiceMatchDiscrepancy> findByInvoiceId(Long invoiceId);
    List<InvoiceMatchDiscrepancy> findByInvoiceIdAndIsResolvedFalse(Long invoiceId);
}
