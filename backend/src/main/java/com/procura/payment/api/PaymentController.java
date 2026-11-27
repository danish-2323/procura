package com.procura.payment.api;

import com.procura.payment.domain.PaymentStatus;
import com.procura.payment.dto.*;
import com.procura.payment.service.*;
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
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Payments & Accounts Payable", description = "Phase 6 Payment Processing, AP Invoices, Batches & Remittance APIs")
public class PaymentController {

    private final PaymentService paymentService;
    private final PaymentBatchService batchService;
    private final SupplierPaymentProfileService profileService;
    private final AccountsPayableService apService;
    private final RemittanceService remittanceService;

    // --- Accounts Payable Summary & Invoices ---
    @GetMapping("/accounts-payable/summary")
    @Operation(summary = "Get AP financial summary metrics")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<AccountsPayableSummaryDto>> getApSummary() {
        return ResponseEntity.ok(ApiResponse.ok(apService.getSummary()));
    }

    @GetMapping("/accounts-payable/invoices")
    @Operation(summary = "Get list of invoices eligible or processed for AP payment")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<AccountsPayableInvoiceDto>>> getApInvoices() {
        return ResponseEntity.ok(ApiResponse.ok(apService.getAccountsPayableInvoices()));
    }

    // --- Payments ---
    @PostMapping("/payments")
    @Operation(summary = "Create new payment instruction (DRAFT)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<PaymentDto>> createPayment(
        @Valid @RequestBody CreatePaymentRequest req,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.created(paymentService.createPayment(req, user)));
    }

    @GetMapping("/payments")
    @Operation(summary = "List all payment instructions")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<PaymentDto>>> getAllPayments(@RequestParam(required = false) PaymentStatus status) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.getAllPayments(status)));
    }

    @GetMapping("/payments/{id}")
    @Operation(summary = "Get payment instruction by ID")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<PaymentDto>> getPaymentById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.getPaymentById(id)));
    }

    @PostMapping("/payments/{id}/submit")
    @Operation(summary = "Submit payment instruction for approval")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<PaymentDto>> submitPayment(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.submitPaymentForApproval(id, user)));
    }

    @PostMapping("/payments/{id}/approve")
    @Operation(summary = "Approve payment instruction (enforces segregation of duties)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<PaymentDto>> approvePayment(
        @PathVariable Long id,
        @RequestParam(required = false, defaultValue = "Approved") String comments,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.approvePayment(id, comments, user)));
    }

    @PostMapping("/payments/{id}/reject")
    @Operation(summary = "Reject payment instruction")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<PaymentDto>> rejectPayment(
        @PathVariable Long id,
        @RequestParam(defaultValue = "Rejected by finance") String comments,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.rejectPayment(id, comments, user)));
    }

    @PostMapping("/payments/{id}/execute")
    @Operation(summary = "Execute approved payment instruction via Sandbox Payment Provider")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<PaymentDto>> executePayment(
        @PathVariable Long id,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.executePayment(id, idempotencyKey, user)));
    }

    @PostMapping("/payments/{id}/cancel")
    @Operation(summary = "Cancel payment instruction")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<PaymentDto>> cancelPayment(
        @PathVariable Long id,
        @RequestParam(defaultValue = "Cancelled by user") String reason,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.cancelPayment(id, reason, user)));
    }

    // --- Payment Batches ---
    @PostMapping("/payment-batches")
    @Operation(summary = "Create payment batch")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<PaymentBatchDto>> createBatch(
        @Valid @RequestBody CreatePaymentBatchRequest req,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.created(batchService.createBatch(req, user)));
    }

    @GetMapping("/payment-batches")
    @Operation(summary = "List all payment batches")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<PaymentBatchDto>>> getAllBatches() {
        return ResponseEntity.ok(ApiResponse.ok(batchService.getAllBatches(null)));
    }

    @GetMapping("/payment-batches/{id}")
    @Operation(summary = "Get payment batch by ID")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<PaymentBatchDto>> getBatchById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.getBatchById(id)));
    }

    @PostMapping("/payment-batches/{id}/approve")
    @Operation(summary = "Approve payment batch")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<PaymentBatchDto>> approveBatch(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.approveBatch(id, user)));
    }

    @PostMapping("/payment-batches/{id}/execute")
    @Operation(summary = "Execute all payments in payment batch independently")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<PaymentBatchDto>> executeBatch(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(batchService.executeBatch(id, user)));
    }

    // --- Supplier Payment Profiles ---
    @PostMapping("/supplier-payment-profiles")
    @Operation(summary = "Create or update supplier bank payment destination profile")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER', 'SUPPLIER')")
    public ResponseEntity<ApiResponse<SupplierPaymentProfileDto>> createProfile(
        @Valid @RequestBody CreateSupplierPaymentProfileRequest req,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(profileService.createOrUpdateProfile(req, user)));
    }

    @PostMapping("/supplier-payment-profiles/{id}/verify")
    @Operation(summary = "Verify supplier payment profile (enables disbursement)")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<SupplierPaymentProfileDto>> verifyProfile(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(profileService.verifyProfile(id, user)));
    }

    @GetMapping("/supplier-payment-profiles")
    @Operation(summary = "List supplier payment profiles")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<SupplierPaymentProfileDto>>> getAllProfiles() {
        return ResponseEntity.ok(ApiResponse.ok(profileService.getAllProfiles()));
    }

    // --- Remittance Advice ---
    @GetMapping("/remittances")
    @Operation(summary = "List remittance advices")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<RemittanceAdviceDto>>> getAllRemittances() {
        return ResponseEntity.ok(ApiResponse.ok(remittanceService.getAllRemittances()));
    }

    @GetMapping("/remittances/{id}")
    @Operation(summary = "Get remittance advice by ID")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'FINANCE_MANAGER', 'AUDITOR')")
    public ResponseEntity<ApiResponse<RemittanceAdviceDto>> getRemittanceById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(remittanceService.getRemittanceById(id)));
    }

    // --- Supplier Portal Isolated Payment Endpoints (BR-40) ---
    @GetMapping("/supplier/my-payments")
    @Operation(summary = "Get payments for authenticated supplier (BR-40)")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<List<PaymentDto>>> getSupplierPayments(
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.getSupplierPayments(user)));
    }

    @GetMapping("/supplier/my-payments/{id}")
    @Operation(summary = "Get specific payment details for authenticated supplier (BR-40)")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<PaymentDto>> getSupplierPaymentById(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(paymentService.getSupplierPaymentById(id, user)));
    }

    @GetMapping("/supplier/my-payment-profile")
    @Operation(summary = "Get payment destination profile for authenticated supplier (BR-40)")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<SupplierPaymentProfileDto>> getMySupplierProfile(
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(profileService.getMySupplierProfile(user)));
    }

    @GetMapping("/supplier/my-remittances")
    @Operation(summary = "Get remittances for authenticated supplier (BR-40)")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<List<RemittanceAdviceDto>>> getSupplierRemittances(
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(remittanceService.getSupplierRemittances(user)));
    }

    @GetMapping("/supplier/my-remittances/{id}")
    @Operation(summary = "Get specific remittance advice for authenticated supplier (BR-40)")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<RemittanceAdviceDto>> getSupplierRemittanceById(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(remittanceService.getSupplierRemittanceById(id, user)));
    }
}
