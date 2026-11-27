package com.procura.rfq.api;

import com.procura.rfq.domain.RfqStatus;
import com.procura.rfq.dto.*;
import com.procura.rfq.service.RfqService;
import com.procura.security.CurrentUser;
import com.procura.shared.pagination.PagedResponse;
import com.procura.shared.pagination.PaginationParams;
import com.procura.shared.response.ApiResponse;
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
@RequestMapping("/api/v1/rfqs")
@RequiredArgsConstructor
public class RfqController {

    private final RfqService rfqService;

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'AUDITOR', 'FINANCE_MANAGER')")
    public ResponseEntity<ApiResponse<PagedResponse<RfqDto>>> listRfqs(
            @RequestParam(required = false) RfqStatus status,
            @RequestParam(required = false) String search,
            @Valid PaginationParams pagination
    ) {
        Page<RfqDto> page = rfqService.searchRfqs(
                status,
                search,
                pagination.toPageable()
        );
        return ResponseEntity.ok(ApiResponse.ok(PagedResponse.from(page)));
    }

    @GetMapping("/invited")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<PagedResponse<RfqDto>>> listInvitedRfqs(
            @Valid PaginationParams pagination,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        Page<RfqDto> page = rfqService.getInvitedRfqsForSupplier(
                currentUser,
                pagination.toPageable()
        );
        return ResponseEntity.ok(ApiResponse.ok(PagedResponse.from(page)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'AUDITOR', 'SUPPLIER')")
    public ResponseEntity<ApiResponse<RfqDto>> getRfq(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(rfqService.getRfqById(id, currentUser)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<RfqDto>> createRfq(
            @Valid @RequestBody CreateRfqRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        RfqDto created = rfqService.createRfq(request, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PostMapping("/{id}/invite")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<Void>> inviteSupplier(
            @PathVariable Long id,
            @RequestParam Long supplierId,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        rfqService.inviteSupplierToRfq(id, supplierId, currentUser);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<RfqDto>> publishRfq(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(rfqService.publishRfq(id, currentUser)));
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<RfqDto>> closeRfq(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(rfqService.closeRfq(id, currentUser)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<RfqDto>> cancelRfq(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(rfqService.cancelRfq(id, currentUser)));
    }

    @PostMapping("/quotations")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<QuotationDto>> submitQuotation(
            @Valid @RequestBody SubmitQuotationRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        QuotationDto submitted = rfqService.submitQuotation(request, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(submitted));
    }

    @GetMapping("/{id}/quotations")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'AUDITOR', 'SUPPLIER')")
    public ResponseEntity<ApiResponse<List<QuotationDto>>> getQuotations(
            @PathVariable Long id,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(rfqService.getQuotationsForRfq(id, currentUser)));
    }

    @GetMapping("/quotations/me")
    @PreAuthorize("hasRole('SUPPLIER')")
    public ResponseEntity<ApiResponse<List<QuotationDto>>> getMyQuotations(
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(rfqService.getQuotationsForCurrentSupplier(currentUser)));
    }

    @PostMapping("/{id}/evaluate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<List<QuotationDto>>> evaluateQuotations(
            @PathVariable Long id,
            @Valid @RequestBody EvaluationWeightsConfig weights,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(rfqService.evaluateQuotations(id, weights, currentUser)));
    }

    @PostMapping("/{id}/award")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'PROCUREMENT_OFFICER')")
    public ResponseEntity<ApiResponse<RfqDto>> awardRfq(
            @PathVariable Long id,
            @Valid @RequestBody AwardRfqRequest request,
            @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(rfqService.awardRfq(id, request, currentUser)));
    }
}
