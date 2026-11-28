package com.procura.ai.api;

import com.procura.ai.domain.DocumentStatus;
import com.procura.ai.dto.*;
import com.procura.ai.service.InvoiceDocumentService;
import com.procura.invoice.dto.InvoiceDto;
import com.procura.invoice.dto.SubmitInvoiceRequest;
import com.procura.invoice.service.InvoiceService;
import com.procura.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/invoice-documents")
@RequiredArgsConstructor
@Tag(name = "AI Invoice Document Extraction", description = "Endpoints for uploading, extracting, reviewing, and submitting invoice documents")
public class InvoiceDocumentController {

    private final InvoiceDocumentService documentService;
    private final InvoiceService invoiceService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('FINANCE_MANAGER', 'FINANCE_DIRECTOR', 'CFO', 'SUPPLIER_ADMIN', 'SUPPLIER', 'PROCUREMENT_OFFICER')")
    @Operation(summary = "Upload invoice document for OCR and AI extraction")
    public ResponseEntity<InvoiceDocumentDto> uploadDocument(
        @RequestParam("file") MultipartFile file,
        @RequestParam(value = "supplierId", required = false) Long supplierId,
        @RequestParam(value = "purchaseOrderId", required = false) Long purchaseOrderId,
        @AuthenticationPrincipal CurrentUser currentUser
    ) {
        InvoiceDocumentDto dto = documentService.uploadDocument(file, supplierId, purchaseOrderId, currentUser);
        return ResponseEntity.ok(dto);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('FINANCE_MANAGER', 'FINANCE_DIRECTOR', 'CFO', 'SUPPLIER_ADMIN', 'SUPPLIER', 'PROCUREMENT_OFFICER')")
    @Operation(summary = "List uploaded invoice documents")
    public ResponseEntity<Page<InvoiceDocumentDto>> listDocuments(
        @RequestParam(value = "supplierId", required = false) Long supplierId,
        @RequestParam(value = "status", required = false) DocumentStatus status,
        Pageable pageable,
        @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(documentService.listDocuments(supplierId, status, pageable, currentUser));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('FINANCE_MANAGER', 'FINANCE_DIRECTOR', 'CFO', 'SUPPLIER_ADMIN', 'SUPPLIER', 'PROCUREMENT_OFFICER')")
    @Operation(summary = "Get document metadata")
    public ResponseEntity<InvoiceDocumentDto> getDocument(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(documentService.getDocument(id, currentUser));
    }

    @GetMapping("/{id}/content")
    @PreAuthorize("hasAnyRole('FINANCE_MANAGER', 'FINANCE_DIRECTOR', 'CFO', 'SUPPLIER_ADMIN', 'SUPPLIER', 'PROCUREMENT_OFFICER')")
    @Operation(summary = "Download or view secure document bytes")
    public ResponseEntity<byte[]> getDocumentContent(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser currentUser
    ) {
        InvoiceDocumentDto meta = documentService.getDocument(id, currentUser);
        byte[] content = documentService.getDocumentContent(id, currentUser);

        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + meta.originalFilename() + "\"")
            .contentType(MediaType.parseMediaType(meta.contentType()))
            .body(content);
    }

    @GetMapping("/{id}/extraction")
    @PreAuthorize("hasAnyRole('FINANCE_MANAGER', 'FINANCE_DIRECTOR', 'CFO', 'SUPPLIER_ADMIN', 'SUPPLIER', 'PROCUREMENT_OFFICER')")
    @Operation(summary = "Get OCR and AI extraction results")
    public ResponseEntity<DocumentExtractionResultDto> getExtractionResult(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(documentService.getExtractionResult(id, currentUser));
    }

    @PutMapping("/{id}/review")
    @PreAuthorize("hasAnyRole('FINANCE_MANAGER', 'FINANCE_DIRECTOR', 'CFO')")
    @Operation(summary = "Review or correct extracted invoice data")
    public ResponseEntity<DocumentExtractionResultDto> reviewExtraction(
        @PathVariable Long id,
        @RequestBody ReviewExtractionRequest req,
        @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(documentService.reviewExtraction(id, req, currentUser));
    }

    @PostMapping("/{id}/reprocess")
    @PreAuthorize("hasAnyRole('FINANCE_MANAGER', 'FINANCE_DIRECTOR', 'CFO')")
    @Operation(summary = "Request reprocessing of an invoice document")
    public ResponseEntity<InvoiceDocumentDto> reprocess(
        @PathVariable Long id,
        @AuthenticationPrincipal CurrentUser currentUser
    ) {
        return ResponseEntity.ok(documentService.reprocessDocument(id, currentUser));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('FINANCE_MANAGER', 'FINANCE_DIRECTOR', 'CFO', 'SUPPLIER_ADMIN', 'SUPPLIER')")
    @Operation(summary = "Submit human-validated extraction into existing Phase 5 Invoice Service")
    public ResponseEntity<InvoiceDto> submitValidatedInvoice(
        @PathVariable Long id,
        @RequestBody SubmitValidatedInvoiceRequest req,
        @AuthenticationPrincipal CurrentUser currentUser
    ) {
        // Enforce document ownership & validation check at service layer
        InvoiceDocumentDto doc = documentService.validateDocumentForSubmission(id, req, currentUser);

        // Map to existing Phase 5 SubmitInvoiceRequest
        List<SubmitInvoiceRequest.SubmitInvoiceItemRequest> itemRequests = req.items().stream()
            .map(i -> new SubmitInvoiceRequest.SubmitInvoiceItemRequest(
                i.purchaseOrderItemId(),
                i.description(),
                i.quantity(),
                i.unitPrice(),
                i.taxRate()
            ))
            .toList();

        Long targetSupplierId = doc.supplierId() != null ? doc.supplierId() : req.supplierId();

        SubmitInvoiceRequest submitReq = new SubmitInvoiceRequest(
            req.invoiceNumber(),
            targetSupplierId,
            req.purchaseOrderId(),
            req.currency() != null ? req.currency() : "INR",
            itemRequests
        );

        // Submit via authoritative Phase 5 InvoiceService (BR-14 duplicate protection, validation, 3-way matching)
        InvoiceDto createdInvoice = invoiceService.submitInvoice(submitReq, currentUser);

        // Link document to newly created invoice
        documentService.linkSubmittedInvoice(id, createdInvoice.id());

        return ResponseEntity.ok(createdInvoice);
    }
}
