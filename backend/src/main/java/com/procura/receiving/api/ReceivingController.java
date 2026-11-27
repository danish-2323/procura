package com.procura.receiving.api;

import com.procura.receiving.dto.CreateGoodsReceiptRequest;
import com.procura.receiving.dto.GoodsReceiptDto;
import com.procura.receiving.service.ReceivingService;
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
@RequestMapping("/api/v1/receiving")
@RequiredArgsConstructor
@Tag(name = "Receiving & Inspection", description = "Goods Receipt & Inspection Intake APIs")
public class ReceivingController {

    private final ReceivingService receivingService;

    @PostMapping
    @Operation(summary = "Create goods receipt against confirmed PO (BR-13, BR-29)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'WAREHOUSE_MANAGER')")
    public ResponseEntity<ApiResponse<GoodsReceiptDto>> createGoodsReceipt(
        @Valid @RequestBody CreateGoodsReceiptRequest req,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.created(receivingService.createGoodsReceipt(req, user)));
    }

    @GetMapping
    @Operation(summary = "List all goods receipts")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<List<GoodsReceiptDto>>> getAllReceipts() {
        return ResponseEntity.ok(ApiResponse.ok(receivingService.getAllReceipts()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get goods receipt by ID")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<GoodsReceiptDto>> getReceiptById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(receivingService.getReceiptById(id)));
    }

    @GetMapping("/po/{poId}")
    @Operation(summary = "Get receipts for specific Purchase Order")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR', 'FINANCE_MANAGER', 'SUPPLIER')")
    public ResponseEntity<ApiResponse<List<GoodsReceiptDto>>> getReceiptsByPurchaseOrder(@PathVariable Long poId) {
        return ResponseEntity.ok(ApiResponse.ok(receivingService.getReceiptsByPurchaseOrder(poId)));
    }
}
