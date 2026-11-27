package com.procura.inventory.service;

import com.procura.catalog.domain.CatalogItem;
import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CatalogItemRepository;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.WarehouseRepository;
import com.procura.inventory.domain.Inventory;
import com.procura.inventory.domain.InventoryMovement;
import com.procura.inventory.domain.InventoryMovementType;
import com.procura.inventory.dto.InventoryDto;
import com.procura.inventory.dto.InventoryMovementDto;
import com.procura.inventory.repo.InventoryMovementRepository;
import com.procura.inventory.repo.InventoryRepository;
import com.procura.shared.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final CatalogItemRepository catalogItemRepository;
    private final CategoryRepository categoryRepository;
    private final WarehouseRepository warehouseRepository;

    @Transactional(readOnly = true)
    public List<InventoryDto> getAllInventory() {
        return inventoryRepository.findAll().stream()
            .map(InventoryDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public InventoryDto getInventoryById(Long id) {
        return inventoryRepository.findById(id)
            .map(InventoryDto::from)
            .orElseThrow(() -> new ResourceNotFoundException("Inventory", id));
    }

    @Transactional(readOnly = true)
    public List<InventoryMovementDto> getMovements(Long inventoryId) {
        return inventoryMovementRepository.findByInventoryIdOrderByCreatedAtDesc(inventoryId).stream()
            .map(InventoryMovementDto::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<InventoryMovementDto> getAllMovements() {
        return inventoryMovementRepository.findAll().stream()
            .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
            .map(InventoryMovementDto::from)
            .toList();
    }

    /**
     * BR-29: Receipt segregation - accepted goods update available inventory,
     * damaged goods enter quarantine. Idempotent check ensures duplicate receipt processing is prevented.
     */
    @Transactional
    public void recordGoodsReceiptIntake(
        Long catalogItemId,
        String itemName,
        Long warehouseId,
        int acceptedQty,
        int damagedQty,
        Long goodsReceiptId,
        String receiptNumber
    ) {
        // Prevent duplicate intake for same receipt
        List<InventoryMovement> existingMovements = inventoryMovementRepository
            .findByReferenceTypeAndReferenceId("GOODS_RECEIPT", goodsReceiptId);
        if (!existingMovements.isEmpty()) {
            log.info("Inventory movements already recorded for GoodsReceipt ID: {}", goodsReceiptId);
            return;
        }

        Inventory inventory = getOrCreateInventory(catalogItemId, itemName, warehouseId);

        if (acceptedQty > 0) {
            inventory.setAvailableQty(inventory.getAvailableQty() + acceptedQty);
            inventory.setUpdatedAt(Instant.now());
            inventoryRepository.save(inventory);

            InventoryMovement acceptedMove = InventoryMovement.builder()
                .inventory(inventory)
                .movementType(InventoryMovementType.RECEIPT_ACCEPTED)
                .quantity(acceptedQty)
                .referenceType("GOODS_RECEIPT")
                .referenceId(goodsReceiptId)
                .remarks("Receipt: " + receiptNumber + " - Accepted goods intake into available stock")
                .build();
            inventoryMovementRepository.save(acceptedMove);
            log.info("BR-29: Added {} accepted items to available inventory ID: {}", acceptedQty, inventory.getId());
        }

        if (damagedQty > 0) {
            inventory.setQuarantineQty(inventory.getQuarantineQty() + damagedQty);
            inventory.setUpdatedAt(Instant.now());
            inventoryRepository.save(inventory);

            InventoryMovement quarantineMove = InventoryMovement.builder()
                .inventory(inventory)
                .movementType(InventoryMovementType.RECEIPT_QUARANTINE)
                .quantity(damagedQty)
                .referenceType("GOODS_RECEIPT")
                .referenceId(goodsReceiptId)
                .remarks("Receipt: " + receiptNumber + " - Damaged goods placed in quarantine hold")
                .build();
            inventoryMovementRepository.save(quarantineMove);
            log.info("BR-29: Placed {} damaged items in quarantine for inventory ID: {}", damagedQty, inventory.getId());
        }
    }

    private Inventory getOrCreateInventory(Long catalogItemId, String itemName, Long warehouseId) {
        if (catalogItemId != null) {
            return inventoryRepository.findByCatalogItemId(catalogItemId)
                .orElseGet(() -> {
                    CatalogItem item = catalogItemRepository.findById(catalogItemId)
                        .orElseThrow(() -> new ResourceNotFoundException("CatalogItem", catalogItemId));
                    Warehouse warehouse = warehouseId != null ? warehouseRepository.findById(warehouseId).orElse(null) : null;
                    return inventoryRepository.save(Inventory.builder()
                        .catalogItem(item)
                        .warehouse(warehouse)
                        .availableQty(0)
                        .quarantineQty(0)
                        .reorderLevel(10)
                        .build());
                });
        }

        // Try lookup by item name
        return catalogItemRepository.findByName(itemName)
            .flatMap(ci -> inventoryRepository.findByCatalogItemId(ci.getId()))
            .orElseGet(() -> {
                // If not found in catalog by name, create a default catalog item or find any existing
                List<CatalogItem> all = catalogItemRepository.findAll();
                CatalogItem fallback = all.isEmpty() ? null : all.get(0);
                if (fallback == null) {
                    Category category = categoryRepository.findAll().stream()
                        .findFirst()
                        .orElseGet(() -> categoryRepository.save(Category.builder()
                            .name("General")
                            .description("General Supplies")
                            .build()));
                    fallback = catalogItemRepository.save(CatalogItem.builder()
                        .name(itemName)
                        .description(itemName)
                        .estimatedPrice(java.math.BigDecimal.valueOf(1000.00))
                        .category(category)
                        .build());
                }
                final CatalogItem chosen = fallback;
                return inventoryRepository.findByCatalogItemId(chosen.getId())
                    .orElseGet(() -> inventoryRepository.save(Inventory.builder()
                        .catalogItem(chosen)
                        .warehouse(warehouseId != null ? warehouseRepository.findById(warehouseId).orElse(null) : null)
                        .availableQty(0)
                        .quarantineQty(0)
                        .reorderLevel(10)
                        .build()));
            });
    }
}
