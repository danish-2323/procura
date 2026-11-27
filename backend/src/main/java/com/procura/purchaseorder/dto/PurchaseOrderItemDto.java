package com.procura.purchaseorder.dto;

import com.procura.purchaseorder.domain.PurchaseOrderItem;

import java.math.BigDecimal;

public record PurchaseOrderItemDto(
    Long id,
    Long requisitionItemId,
    String name,
    Integer quantity,
    BigDecimal unitPrice,
    BigDecimal taxRate,
    BigDecimal lineTotal
) {
    public static PurchaseOrderItemDto from(PurchaseOrderItem item) {
        return new PurchaseOrderItemDto(
            item.getId(),
            item.getRequisitionItem() != null ? item.getRequisitionItem().getId() : null,
            item.getName(),
            item.getQuantity(),
            item.getUnitPrice(),
            item.getTaxRate(),
            item.getLineTotal()
        );
    }
}
