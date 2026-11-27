package com.procura.invoice.api;

import com.procura.invoice.domain.InvoiceStatus;
import com.procura.invoice.dto.InvoiceDto;
import com.procura.invoice.dto.ResolveDiscrepancyRequest;
import com.procura.invoice.dto.SubmitInvoiceRequest;
import com.procura.invoice.service.InvoiceService;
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
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
@Tag(name = "Invoices", description = "Invoice Lifecycle, 3-Way Matching & Accounts Payable APIs")
public class InvoiceController {

    private final InvoiceService invoiceService;

    @PostMapping
    @Operation(summary = "Submit new invoice against Purchase Order (triggers 3-way match)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER', 'SUPPLIER')")
    public ResponseEntity<ApiResponse<InvoiceDto>> submitInvoice(
        @Valid @RequestBody SubmitInvoiceRequest req,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.created(invoiceService.submitInvoice(req, user)));
    }

    @GetMapping
    @Operation(summary = "List all invoices (with optional status filter)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<InvoiceDto>>> getAllInvoices(
        @RequestParam(required = false) InvoiceStatus status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(invoiceService.getAllInvoices(status)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get invoice by ID with 3-way match and discrepancy details")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<InvoiceDto>> getInvoiceById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(invoiceService.getInvoiceById(id)));
    }

    @PutMapping("/discrepancies/{discrepancyId}/override")
    @Operation(summary = "Override discrepancy with mandatory justification (BR-15)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<InvoiceDto>> resolveDiscrepancy(
        @PathVariable Long discrepancyId,
        @Valid @RequestBody ResolveDiscrepancyRequest req,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(invoiceService.resolveDiscrepancy(discrepancyId, req, user)));
    }

    @PutMapping("/{id}/approve")
    @Operation(summary = "Final approval of invoice (triggers COMMIT -> SPEND transition & UNCOMMIT residual) (BR-25, BR-26, BR-27)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<InvoiceDto>> approveInvoice(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(invoiceService.approveInvoice(id, user)));
    }

    @GetMapping("/supplier/my-invoices")
    @Operation(summary = "Get invoices for authenticated supplier (BR-11)")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<List<InvoiceDto>>> getSupplierInvoices(
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(invoiceService.getSupplierInvoices(user)));
    }

    @GetMapping("/supplier/my-invoices/{id}")
    @Operation(summary = "Get specific invoice details for authenticated supplier (BR-11)")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<InvoiceDto>> getSupplierInvoiceById(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(invoiceService.getSupplierInvoiceById(id, user)));
    }
}
