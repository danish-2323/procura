package com.procura.inventory;

import com.procura.catalog.domain.CatalogItem;
import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CatalogItemRepository;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.WarehouseRepository;
import com.procura.inventory.dto.InventoryDto;
import com.procura.inventory.dto.InventoryMovementDto;
import com.procura.inventory.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class InventoryMovementTest {

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private CatalogItemRepository catalogItemRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private WarehouseRepository warehouseRepository;

    private CatalogItem testItem;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        Category category = categoryRepository.findByName("IT & Hardware")
            .orElseGet(() -> categoryRepository.save(Category.builder()
                .name("IT & Hardware")
                .description("Tech items")
                .build()));

        testItem = catalogItemRepository.save(CatalogItem.builder()
            .name("Test Display Monitor " + System.currentTimeMillis())
            .description("4K Monitor")
            .category(category)
            .estimatedPrice(BigDecimal.valueOf(25000.00))
            .currency("INR")
            .isActive(true)
            .build());

        warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-INV-" + System.currentTimeMillis())
            .name("Inventory Intake Warehouse")
            .build());
    }

    @Test
    @DisplayName("BR-29: Accepted goods increase available stock; Damaged goods enter quarantine; Missing goods don't increase stock")
    void br29_inventoryReceiptSegregation() {
        // Receipt intake: 8 accepted, 2 damaged, 1 missing
        inventoryService.recordGoodsReceiptIntake(
            testItem.getId(),
            testItem.getName(),
            warehouse.getId(),
            8,
            2,
            999L,
            "GR-TEST-999"
        );

        List<InventoryDto> list = inventoryService.getAllInventory().stream()
            .filter(inv -> inv.catalogItemId().equals(testItem.getId()))
            .toList();

        assertThat(list).hasSize(1);
        InventoryDto inv = list.get(0);
        assertThat(inv.availableQty()).isEqualTo(8);
        assertThat(inv.quarantineQty()).isEqualTo(2);

        // Verify movement ledger
        List<InventoryMovementDto> movements = inventoryService.getMovements(inv.id());
        assertThat(movements).hasSize(2); // One for ACCEPTED, one for QUARANTINE
    }
}
