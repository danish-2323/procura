package com.procura.purchaseorder.api;

import com.procura.purchaseorder.domain.PurchaseOrderStatus;
import com.procura.purchaseorder.dto.CreatePurchaseOrderRequest;
import com.procura.purchaseorder.dto.PurchaseOrderDto;
import com.procura.purchaseorder.service.PurchaseOrderService;
import com.procura.security.CurrentUser;
import com.procura.shared.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/purchase-orders")
@RequiredArgsConstructor
@Tag(name = "Purchase Orders", description = "Purchase Order Lifecycle Management APIs")
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;

    @PostMapping
    @Operation(summary = "Generate Purchase Order from approved requisition/award")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<PurchaseOrderDto>> createPurchaseOrder(
        @Valid @RequestBody CreatePurchaseOrderRequest req,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.created(purchaseOrderService.createPurchaseOrder(req, user)));
    }

    @GetMapping
    @Operation(summary = "List all Purchase Orders")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER', 'FINANCE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<PurchaseOrderDto>>> getAllPurchaseOrders(
        @RequestParam(required = false) PurchaseOrderStatus status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(purchaseOrderService.getAllPurchaseOrders(status)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get Purchase Order by ID")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER', 'FINANCE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<PurchaseOrderDto>> getPurchaseOrderById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(purchaseOrderService.getPurchaseOrderById(id)));
    }

    @PutMapping("/{id}/confirm")
    @Operation(summary = "Confirm Purchase Order (triggers budget commitment)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<PurchaseOrderDto>> confirmPurchaseOrder(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(purchaseOrderService.confirmPurchaseOrder(id, user)));
    }

    @PutMapping("/{id}/cancel")
    @Operation(summary = "Cancel Purchase Order (triggers budget uncommit)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<PurchaseOrderDto>> cancelPurchaseOrder(
        @PathVariable Long id,
        @RequestParam(defaultValue = "Cancelled by procurement") String reason,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(purchaseOrderService.cancelPurchaseOrder(id, user, reason)));
    }

    @PutMapping("/{id}/close")
    @Operation(summary = "Close Purchase Order (short-close unfulfilled quantities and allow residual commitment release)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<PurchaseOrderDto>> closePurchaseOrder(
        @PathVariable Long id,
        @RequestParam(defaultValue = "Closed by procurement/finance") String reason,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(purchaseOrderService.closePurchaseOrder(id, user, reason)));
    }

    @GetMapping("/supplier/my-orders")
    @Operation(summary = "Get purchase orders for authenticated supplier (BR-11)")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<List<PurchaseOrderDto>>> getSupplierPurchaseOrders(
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(purchaseOrderService.getSupplierPurchaseOrders(user)));
    }

    @GetMapping("/supplier/my-orders/{id}")
    @Operation(summary = "Get specific purchase order for authenticated supplier (BR-11)")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<PurchaseOrderDto>> getSupplierPurchaseOrderById(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(purchaseOrderService.getSupplierPurchaseOrderById(id, user)));
    }

    @PutMapping("/supplier/my-orders/{id}/acknowledge")
    @Operation(summary = "Acknowledge purchase order by authenticated supplier")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<PurchaseOrderDto>> acknowledgePurchaseOrder(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(purchaseOrderService.acknowledgePurchaseOrder(id, user)));
    }
}
