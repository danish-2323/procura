package com.procura.receiving.dto;

import com.procura.receiving.domain.GoodsReceiptItem;

public record GoodsReceiptItemDto(
    Long id,
    Long poItemId,
    String poItemName,
    Integer acceptedQty,
    Integer damagedQty,
    Integer missingQty,
    Integer totalReceivedQty,
    String remarks
) {
    public static GoodsReceiptItemDto from(GoodsReceiptItem item) {
        return new GoodsReceiptItemDto(
            item.getId(),
            item.getPoItem().getId(),
            item.getPoItem().getName(),
            item.getAcceptedQty(),
            item.getDamagedQty(),
            item.getMissingQty(),
            item.getTotalReceived(),
            item.getRemarks()
        );
    }
}
