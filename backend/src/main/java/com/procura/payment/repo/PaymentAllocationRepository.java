package com.procura.payment.repo;

import com.procura.payment.domain.PaymentAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocation, Long> {
    List<PaymentAllocation> findByInvoiceId(Long invoiceId);
    List<PaymentAllocation> findByPaymentId(Long paymentId);

    @Query("SELECT COALESCE(SUM(pa.allocatedAmount), 0) FROM PaymentAllocation pa " +
           "WHERE pa.invoice.id = :invoiceId AND pa.payment.status NOT IN ('CANCELLED', 'REJECTED')")
    BigDecimal sumAllocatedAmountByInvoiceId(@Param("invoiceId") Long invoiceId);

    @Query("SELECT COALESCE(SUM(pa.allocatedAmount), 0) FROM PaymentAllocation pa " +
           "WHERE pa.invoice.id = :invoiceId AND pa.payment.status = 'PAID'")
    BigDecimal sumSettledAmountByInvoiceId(@Param("invoiceId") Long invoiceId);

    @Query("SELECT COALESCE(SUM(pa.allocatedAmount), 0) FROM PaymentAllocation pa " +
           "WHERE pa.invoice.id = :invoiceId AND pa.payment.status = 'PAID' AND pa.payment.id <> :paymentId")
    BigDecimal sumSettledAmountByInvoiceIdExcludingPayment(@Param("invoiceId") Long invoiceId, @Param("paymentId") Long paymentId);
}

