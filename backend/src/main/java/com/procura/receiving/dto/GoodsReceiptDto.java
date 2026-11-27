package com.procura.receiving.dto;

import com.procura.receiving.domain.GoodsReceipt;

import java.time.Instant;
import java.util.List;

public record GoodsReceiptDto(
    Long id,
    String receiptNumber,
    Long purchaseOrderId,
    String poNumber,
    Long warehouseId,
    String warehouseName,
    Long receivedById,
    String receivedByName,
    Instant receivedAt,
    List<GoodsReceiptItemDto> items
) {
    public static GoodsReceiptDto from(GoodsReceipt gr) {
        return new GoodsReceiptDto(
            gr.getId(),
            gr.getReceiptNumber(),
            gr.getPurchaseOrder().getId(),
            gr.getPurchaseOrder().getPoNumber(),
            gr.getWarehouse().getId(),
            gr.getWarehouse().getName(),
            gr.getReceivedBy().getId(),
            gr.getReceivedBy().getFullName(),
            gr.getReceivedAt(),
            gr.getItems().stream().map(GoodsReceiptItemDto::from).toList()
        );
    }
}
