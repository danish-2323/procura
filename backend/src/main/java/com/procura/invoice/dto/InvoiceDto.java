package com.procura.invoice.dto;

import com.procura.invoice.domain.Invoice;
import com.procura.invoice.domain.InvoiceStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record InvoiceDto(
    Long id,
    String type,
    String invoiceNumber,
    Long supplierId,
    String supplierCompanyName,
    Long purchaseOrderId,
    String poNumber,
    BigDecimal subtotal,
    BigDecimal tax,
    BigDecimal total,
    String currency,
    InvoiceStatus status,
    String fileKey,
    String matchResultJson,
    List<InvoiceItemDto> items,
    List<InvoiceMatchDiscrepancyDto> discrepancies,
    Instant createdAt,
    Instant updatedAt
) {
    public static InvoiceDto from(Invoice inv) {
        return new InvoiceDto(
            inv.getId(),
            inv.getType(),
            inv.getInvoiceNumber(),
            inv.getSupplier().getId(),
            inv.getSupplier().getCompanyName(),
            inv.getPurchaseOrder().getId(),
            inv.getPurchaseOrder().getPoNumber(),
            inv.getSubtotal(),
            inv.getTax(),
            inv.getTotal(),
            inv.getCurrency(),
            inv.getStatus(),
            inv.getFileKey(),
            inv.getMatchResultJson(),
            inv.getItems().stream().map(InvoiceItemDto::from).toList(),
            inv.getDiscrepancies().stream().map(InvoiceMatchDiscrepancyDto::from).toList(),
            inv.getCreatedAt(),
            inv.getUpdatedAt()
        );
    }
}
