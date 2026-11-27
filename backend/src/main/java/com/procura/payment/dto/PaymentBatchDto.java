package com.procura.payment.dto;

import com.procura.payment.domain.PaymentBatch;
import com.procura.payment.domain.PaymentBatchStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PaymentBatchDto(
    Long id,
    String batchReference,
    String batchName,
    PaymentBatchStatus status,
    BigDecimal totalAmount,
    String currency,
    String createdByName,
    String approvedByName,
    Instant approvedAt,
    Instant executedAt,
    Instant createdAt,
    List<PaymentDto> payments
) {
    public static PaymentBatchDto from(PaymentBatch b) {
        return new PaymentBatchDto(
            b.getId(),
            b.getBatchReference(),
            b.getBatchName(),
            b.getStatus(),
            b.getTotalAmount(),
            b.getCurrency(),
            b.getCreatedBy().getFullName(),
            b.getApprovedBy() != null ? b.getApprovedBy().getFullName() : null,
            b.getApprovedAt(),
            b.getExecutedAt(),
            b.getCreatedAt(),
            b.getPayments().stream().map(PaymentDto::from).toList()
        );
    }
}
