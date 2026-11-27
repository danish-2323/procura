package com.procura.receiving.dto;

import jakarta.validation.constraints.NotNull;
import java.util.List;

public record CreateGoodsReceiptRequest(
    @NotNull Long purchaseOrderId,
    Long warehouseId,
    @NotNull List<CreateGoodsReceiptItemRequest> items
) {
    public record CreateGoodsReceiptItemRequest(
        @NotNull Long poItemId,
        Integer acceptedQty,
        Integer damagedQty,
        Integer missingQty,
        String remarks
    ) {}
}
