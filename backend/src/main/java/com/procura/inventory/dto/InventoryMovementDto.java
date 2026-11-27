package com.procura.inventory.dto;

import com.procura.inventory.domain.InventoryMovement;
import com.procura.inventory.domain.InventoryMovementType;

import java.time.Instant;

public record InventoryMovementDto(
    Long id,
    Long inventoryId,
    String itemName,
    InventoryMovementType movementType,
    Integer quantity,
    String referenceType,
    Long referenceId,
    String remarks,
    Instant createdAt
) {
    public static InventoryMovementDto from(InventoryMovement m) {
        return new InventoryMovementDto(
            m.getId(),
            m.getInventory().getId(),
            m.getInventory().getCatalogItem().getName(),
            m.getMovementType(),
            m.getQuantity(),
            m.getReferenceType(),
            m.getReferenceId(),
            m.getRemarks(),
            m.getCreatedAt()
        );
    }
}
