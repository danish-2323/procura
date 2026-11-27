package com.procura.inventory.api;

import com.procura.inventory.dto.InventoryDto;
import com.procura.inventory.dto.InventoryMovementDto;
import com.procura.inventory.service.InventoryService;
import com.procura.shared.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
@Tag(name = "Inventory", description = "Inventory Stock & Movement APIs")
public class InventoryController {

    private final InventoryService inventoryService;

    @GetMapping
    @Operation(summary = "List all inventory stock")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<List<InventoryDto>>> getAllInventory() {
        return ResponseEntity.ok(ApiResponse.ok(inventoryService.getAllInventory()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get inventory item details by ID")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<InventoryDto>> getInventoryById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(inventoryService.getInventoryById(id)));
    }

    @GetMapping("/{id}/movements")
    @Operation(summary = "Get movements for inventory item")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<List<InventoryMovementDto>>> getMovements(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(inventoryService.getMovements(id)));
    }

    @GetMapping("/movements")
    @Operation(summary = "Get all inventory movements")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<List<InventoryMovementDto>>> getAllMovements() {
        return ResponseEntity.ok(ApiResponse.ok(inventoryService.getAllMovements()));
    }
}
