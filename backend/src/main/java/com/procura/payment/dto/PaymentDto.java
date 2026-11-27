package com.procura.payment.dto;

import com.procura.payment.domain.Payment;
import com.procura.payment.domain.PaymentAllocation;
import com.procura.payment.domain.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PaymentDto(
    Long id,
    String paymentReference,
    Long batchId,
    String batchReference,
    Long supplierId,
    String supplierName,
    Long departmentId,
    String departmentName,
    String currency,
    BigDecimal amount,
    String paymentMethod,
    PaymentStatus status,
    LocalDate scheduledDate,
    Instant initiatedAt,
    Instant executedAt,
    String providerTransactionRef,
    String failureReason,
    Integer retryCount,
    String createdByName,
    String approvedByName,
    Instant approvedAt,
    Instant createdAt,
    List<PaymentAllocationDto> allocations
) {
    public static PaymentDto from(Payment p) {
        return new PaymentDto(
            p.getId(),
            p.getPaymentReference(),
            p.getBatch() != null ? p.getBatch().getId() : null,
            p.getBatch() != null ? p.getBatch().getBatchReference() : null,
            p.getSupplier().getId(),
            p.getSupplier().getCompanyName(),
            p.getDepartment() != null ? p.getDepartment().getId() : null,
            p.getDepartment() != null ? p.getDepartment().getName() : null,
            p.getCurrency(),
            p.getAmount(),
            p.getPaymentMethod(),
            p.getStatus(),
            p.getScheduledDate(),
            p.getInitiatedAt(),
            p.getExecutedAt(),
            p.getProviderTransactionRef(),
            p.getFailureReason(),
            p.getRetryCount(),
            p.getCreatedBy().getFullName(),
            p.getApprovedBy() != null ? p.getApprovedBy().getFullName() : null,
            p.getApprovedAt(),
            p.getCreatedAt(),
            p.getAllocations().stream().map(PaymentAllocationDto::from).toList()
        );
    }

    public record PaymentAllocationDto(
        Long id,
        Long invoiceId,
        String invoiceNumber,
        BigDecimal invoiceTotal,
        BigDecimal allocatedAmount,
        String allocationStatus
    ) {
        public static PaymentAllocationDto from(PaymentAllocation a) {
            return new PaymentAllocationDto(
                a.getId(),
                a.getInvoice().getId(),
                a.getInvoice().getInvoiceNumber(),
                a.getInvoice().getTotal(),
                a.getAllocatedAmount(),
                a.getAllocationStatus()
            );
        }
    }
}
