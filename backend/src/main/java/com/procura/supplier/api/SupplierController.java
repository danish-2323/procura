package com.procura.supplier.api;

import com.procura.security.CurrentUser;
import com.procura.shared.pagination.PagedResponse;
import com.procura.shared.pagination.PaginationParams;
import com.procura.shared.response.ApiResponse;
import com.procura.supplier.domain.SupplierStatus;
import com.procura.supplier.dto.*;
import com.procura.supplier.service.SupplierService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/suppliers")
@RequiredArgsConstructor
public class SupplierController {

    private final SupplierService supplierService;

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'AUDITOR', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<PagedResponse<SupplierDto>>> listSuppliers(
            @RequestParam(required = false) SupplierStatus status,
            @RequestParam(required = false) String search,
            @Valid PaginationParams pagination
    ) {
        Page<SupplierDto> page = supplierService.searchSuppliers(
                status,
                search,
                pagination.toPageable()
        );
        return ResponseEntity.ok(ApiResponse.ok(PagedResponse.from(page)));
    }

    @GetMapping("/eligible")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<List<SupplierDto>>> getEligibleSuppliers() {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.getEligibleSuppliersForRfq()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'AUDITOR', 'SUPPLIER')")
    public ResponseEntity<ApiResponse<SupplierDto>> getSupplier(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.getSupplierById(id, currentUser)));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<SupplierDto>> getMyProfile(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Long supplierId = supplierService.getSupplierIdForUser(currentUser.getId());
        if (supplierId == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.ok(null));
        }
        return ResponseEntity.ok(ApiResponse.ok(supplierService.getSupplierById(supplierId, currentUser)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierDto>> createSupplier(
            @Valid @RequestBody CreateSupplierRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        SupplierDto created = supplierService.createSupplier(request, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PostMapping("/{id}/verify")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierDto>> verifySupplier(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.verifySupplier(id, currentUser)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierDto>> rejectSupplier(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.rejectSupplier(id, currentUser)));
    }

    @PostMapping("/{id}/restrict")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierDto>> restrictSupplier(
            @PathVariable Long id,
            @RequestParam(defaultValue = "Compliance review") String reason,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.restrictSupplier(id, reason, currentUser)));
    }

    @PostMapping("/{id}/blacklist")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierDto>> blacklistSupplier(
            @PathVariable Long id,
            @RequestParam boolean blacklisted,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.setBlacklistStatus(id, blacklisted, currentUser)));
    }

    @PostMapping("/{id}/documents")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'SUPPLIER')")
    public ResponseEntity<ApiResponse<SupplierDocumentDto>> uploadDocument(
            @PathVariable Long id,
            @Valid @RequestBody UploadDocumentRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        SupplierDocumentDto doc = supplierService.uploadDocument(id, request, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(doc));
    }

    @PostMapping("/documents/{documentId}/verify")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<SupplierDocumentDto>> verifyDocument(
            @PathVariable Long documentId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(supplierService.verifyDocument(documentId, currentUser)));
    }
}
