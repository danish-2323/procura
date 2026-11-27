package com.procura.invoice.repo;

import com.procura.invoice.domain.DuplicateInvoiceQueue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DuplicateInvoiceQueueRepository extends JpaRepository<DuplicateInvoiceQueue, Long> {
    List<DuplicateInvoiceQueue> findBySupplierId(Long supplierId);
    List<DuplicateInvoiceQueue> findByStatus(String status);
}
