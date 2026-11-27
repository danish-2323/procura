package com.procura.inventory.dto;

import com.procura.inventory.domain.Inventory;

import java.time.Instant;

public record InventoryDto(
    Long id,
    Long catalogItemId,
    String itemName,
    String itemDescription,
    Long warehouseId,
    String warehouseCode,
    String warehouseName,
    Integer availableQty,
    Integer quarantineQty,
    Integer reorderLevel,
    Instant updatedAt
) {
    public static InventoryDto from(Inventory inv) {
        return new InventoryDto(
            inv.getId(),
            inv.getCatalogItem().getId(),
            inv.getCatalogItem().getName(),
            inv.getCatalogItem().getDescription(),
            inv.getWarehouse() != null ? inv.getWarehouse().getId() : null,
            inv.getWarehouse() != null ? inv.getWarehouse().getCode() : null,
            inv.getWarehouse() != null ? inv.getWarehouse().getName() : null,
            inv.getAvailableQty(),
            inv.getQuarantineQty(),
            inv.getReorderLevel(),
            inv.getUpdatedAt()
        );
    }
}
