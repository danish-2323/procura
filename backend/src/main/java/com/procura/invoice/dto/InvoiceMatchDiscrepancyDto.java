package com.procura.invoice.dto;

import com.procura.invoice.domain.InvoiceMatchDiscrepancy;

import java.math.BigDecimal;
import java.time.Instant;

public record InvoiceMatchDiscrepancyDto(
    Long id,
    Long invoiceId,
    Long invoiceItemId,
    String discrepancyType,
    String expectedValue,
    String actualValue,
    BigDecimal varianceAmount,
    String reason,
    Boolean isResolved,
    String resolutionJustification,
    Long resolvedById,
    String resolvedByName,
    Instant resolvedAt,
    Instant createdAt
) {
    public static InvoiceMatchDiscrepancyDto from(InvoiceMatchDiscrepancy d) {
        return new InvoiceMatchDiscrepancyDto(
            d.getId(),
            d.getInvoice().getId(),
            d.getInvoiceItem() != null ? d.getInvoiceItem().getId() : null,
            d.getDiscrepancyType(),
            d.getExpectedValue(),
            d.getActualValue(),
            d.getVarianceAmount(),
            d.getReason(),
            d.getIsResolved(),
            d.getResolutionJustification(),
            d.getResolvedBy() != null ? d.getResolvedBy().getId() : null,
            d.getResolvedBy() != null ? d.getResolvedBy().getFullName() : null,
            d.getResolvedAt(),
            d.getCreatedAt()
        );
    }
}
