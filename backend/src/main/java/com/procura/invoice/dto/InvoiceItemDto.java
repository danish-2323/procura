package com.procura.invoice.dto;

import com.procura.invoice.domain.InvoiceItem;

import java.math.BigDecimal;

public record InvoiceItemDto(
    Long id,
    Long poItemId,
    String description,
    Integer quantity,
    BigDecimal unitPrice,
    BigDecimal taxRate,
    BigDecimal lineTotal
) {
    public static InvoiceItemDto from(InvoiceItem item) {
        return new InvoiceItemDto(
            item.getId(),
            item.getPoItem() != null ? item.getPoItem().getId() : null,
            item.getDescription(),
            item.getQuantity(),
            item.getUnitPrice(),
            item.getTaxRate(),
            item.getLineTotal()
        );
    }
}
