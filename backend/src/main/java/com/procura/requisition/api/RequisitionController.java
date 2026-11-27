package com.procura.requisition.api;

import com.procura.requisition.dto.*;
import com.procura.requisition.service.RequisitionService;
import com.procura.security.CurrentUser;
import com.procura.shared.pagination.PagedResponse;
import com.procura.shared.pagination.PaginationParams;
import com.procura.shared.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/requisitions")
@RequiredArgsConstructor
@Tag(name = "Requisition Management", description = "Requisitions creation, lifecycle transitions, and approvals")
public class RequisitionController {

    private final RequisitionService requisitionService;

    @PostMapping
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'DEPARTMENT_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Create draft requisition with line items")
    public ResponseEntity<ApiResponse<RequisitionDto>> createDraft(
        @Valid @RequestBody CreateRequisitionRequest request,
        @AuthenticationPrincipal CurrentUser principal,
        HttpServletRequest httpRequest
    ) {
        RequisitionDto created = requisitionService.createDraft(
            request, principal, getClientIp(httpRequest), getOrCreateTraceId(httpRequest)
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'DEPARTMENT_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Update draft requisition items or details (BR-02: DRAFT only)")
    public ResponseEntity<ApiResponse<RequisitionDto>> updateDraft(
        @PathVariable Long id,
        @Valid @RequestBody UpdateRequisitionRequest request,
        @AuthenticationPrincipal CurrentUser principal,
        HttpServletRequest httpRequest
    ) {
        RequisitionDto updated = requisitionService.updateDraft(
            id, request, principal, getClientIp(httpRequest), getOrCreateTraceId(httpRequest)
        );
        return ResponseEntity.ok(ApiResponse.ok(updated, "Requisition updated successfully"));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'DEPARTMENT_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Submit requisition for approval chain generation")
    public ResponseEntity<ApiResponse<RequisitionDto>> submitRequisition(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser principal,
        HttpServletRequest httpRequest
    ) {
        RequisitionDto submitted = requisitionService.submitRequisition(
            id, principal, getClientIp(httpRequest), getOrCreateTraceId(httpRequest)
        );
        return ResponseEntity.ok(ApiResponse.ok(submitted, "Requisition submitted for approval"));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('DEPARTMENT_MANAGER', 'FINANCE_MANAGER', 'DIRECTOR', 'SUPER_ADMIN')")
    @Operation(summary = "Approve current step (BR-01, BR-04, BR-05, BR-08, BR-22)")
    public ResponseEntity<ApiResponse<RequisitionDto>> approveRequisition(
        @PathVariable Long id,
        @RequestBody(required = false) ApproveRequisitionRequest request,
        @AuthenticationPrincipal CurrentUser principal,
        HttpServletRequest httpRequest
    ) {
        ApproveRequisitionRequest req = request != null ? request : new ApproveRequisitionRequest(null, null);
        RequisitionDto approved = requisitionService.approveRequisition(
            id, req, principal, getClientIp(httpRequest), getOrCreateTraceId(httpRequest)
        );
        return ResponseEntity.ok(ApiResponse.ok(approved, "Requisition step approved"));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('DEPARTMENT_MANAGER', 'FINANCE_MANAGER', 'DIRECTOR', 'SUPER_ADMIN')")
    @Operation(summary = "Reject requisition step with mandatory comment")
    public ResponseEntity<ApiResponse<RequisitionDto>> rejectRequisition(
        @PathVariable Long id,
        @Valid @RequestBody RejectRequisitionRequest request,
        @AuthenticationPrincipal CurrentUser principal,
        HttpServletRequest httpRequest
    ) {
        RequisitionDto rejected = requisitionService.rejectRequisition(
            id, request, principal, getClientIp(httpRequest), getOrCreateTraceId(httpRequest)
        );
        return ResponseEntity.ok(ApiResponse.ok(rejected, "Requisition rejected"));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'DEPARTMENT_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Cancel requisition (releases reserved budget if approved per BR-22)")
    public ResponseEntity<ApiResponse<RequisitionDto>> cancelRequisition(
        @PathVariable Long id,
        @RequestBody(required = false) CancelRequisitionRequest request,
        @AuthenticationPrincipal CurrentUser principal,
        HttpServletRequest httpRequest
    ) {
        CancelRequisitionRequest req = request != null ? request : new CancelRequisitionRequest(null);
        RequisitionDto cancelled = requisitionService.cancelRequisition(
            id, req, principal, getClientIp(httpRequest), getOrCreateTraceId(httpRequest)
        );
        return ResponseEntity.ok(ApiResponse.ok(cancelled, "Requisition cancelled"));
    }

    @PostMapping("/{id}/clone")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'DEPARTMENT_MANAGER', 'SUPER_ADMIN')")
    @Operation(summary = "Clone rejected or existing requisition into new DRAFT")
    public ResponseEntity<ApiResponse<RequisitionDto>> cloneRequisition(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser principal,
        HttpServletRequest httpRequest
    ) {
        RequisitionDto cloned = requisitionService.cloneRequisition(
            id, principal, getClientIp(httpRequest), getOrCreateTraceId(httpRequest)
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(cloned));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get requisition details including line items and approval timeline")
    public ResponseEntity<ApiResponse<RequisitionDto>> getRequisition(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser principal
    ) {
        RequisitionDto requisition = requisitionService.getRequisition(id, principal);
        return ResponseEntity.ok(ApiResponse.ok(requisition));
    }

    @GetMapping
    @Operation(summary = "List requisitions with pagination and role-based department scoping")
    public ResponseEntity<ApiResponse<PagedResponse<RequisitionDto>>> listRequisitions(
        @RequestParam(defaultValue = "0") Integer page,
        @RequestParam(defaultValue = "20") Integer size,
        @RequestParam(defaultValue = "createdAt") String sortBy,
        @RequestParam(defaultValue = "desc") String sortDir,
        @AuthenticationPrincipal CurrentUser principal
    ) {
        PaginationParams params = new PaginationParams(page, size, sortBy, sortDir);
        PagedResponse<RequisitionDto> response = requisitionService.listRequisitions(params, principal);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/approvals/inbox")
    @PreAuthorize("hasAnyRole('DEPARTMENT_MANAGER', 'FINANCE_MANAGER', 'DIRECTOR', 'SUPER_ADMIN')")
    @Operation(summary = "Get list of requisitions awaiting current user's approval")
    public ResponseEntity<ApiResponse<List<RequisitionDto>>> getApprovalInbox(
        @AuthenticationPrincipal CurrentUser principal
    ) {
        List<RequisitionDto> inbox = requisitionService.getApprovalInbox(principal);
        return ResponseEntity.ok(ApiResponse.ok(inbox));
    }

    private String getClientIp(HttpServletRequest request) {
        String xfHeader = request.getHeader("X-Forwarded-For");
        if (xfHeader == null || xfHeader.isBlank()) {
            return request.getRemoteAddr();
        }
        return xfHeader.split(",")[0].trim();
    }

    private String getOrCreateTraceId(HttpServletRequest request) {
        String traceId = request.getHeader("X-Trace-Id");
        return (traceId != null && !traceId.isBlank()) ? traceId : UUID.randomUUID().toString();
    }
}
