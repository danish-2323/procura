package com.procura.invoice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public record SubmitInvoiceRequest(
    @NotBlank String invoiceNumber,
    @NotNull Long supplierId,
    @NotNull Long purchaseOrderId,
    String currency,
    List<SubmitInvoiceItemRequest> items
) {
    public record SubmitInvoiceItemRequest(
        @NotNull Long poItemId,
        @NotBlank String description,
        @NotNull Integer quantity,
        @NotNull BigDecimal unitPrice,
        BigDecimal taxRate
    ) {}
}
