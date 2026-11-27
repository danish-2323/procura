package com.procura.requisition.dto;

import com.procura.requisition.domain.RequisitionItem;

import java.math.BigDecimal;

public record RequisitionItemDto(
    Long id,
    Long categoryId,
    String categoryName,
    Long catalogItemId,
    String name,
    Integer quantity,
    BigDecimal estimatedPrice,
    BigDecimal lineTotal
) {
    public static RequisitionItemDto from(RequisitionItem item) {
        return new RequisitionItemDto(
            item.getId(),
            item.getCategory() != null ? item.getCategory().getId() : null,
            item.getCategory() != null ? item.getCategory().getName() : null,
            item.getCatalogItemId(),
            item.getName(),
            item.getQuantity(),
            item.getEstimatedPrice(),
            item.getLineTotal()
        );
    }
}
