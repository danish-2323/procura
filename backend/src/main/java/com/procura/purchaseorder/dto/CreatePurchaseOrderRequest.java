package com.procura.purchaseorder.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public record CreatePurchaseOrderRequest(
    @NotNull Long requisitionId,
    Long quotationId,
    Long awardId,
    @NotNull Long supplierId,
    @NotNull Long shipToWarehouseId,
    List<CreatePurchaseOrderItemRequest> items
) {
    public record CreatePurchaseOrderItemRequest(
        Long requisitionItemId,
        @NotNull String name,
        @NotNull Integer quantity,
        @NotNull BigDecimal unitPrice,
        BigDecimal taxRate
    ) {}
}
