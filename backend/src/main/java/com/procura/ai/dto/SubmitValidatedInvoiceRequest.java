package com.procura.ai.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Payload used to submit human-validated data directly into Phase 5 SubmitInvoiceRequest.
 */
public record SubmitValidatedInvoiceRequest(
    String invoiceNumber,
    Long supplierId,
    Long purchaseOrderId,
    String currency,
    List<SubmitValidatedInvoiceItemRequest> items
) {
    public record SubmitValidatedInvoiceItemRequest(
        Long purchaseOrderItemId,
        String description,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal taxRate
    ) {}
}
