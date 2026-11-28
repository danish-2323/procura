package com.procura.ai.dto;

import com.procura.ai.domain.DocumentStatus;
import com.procura.ai.domain.InvoiceDocument;

import java.time.Instant;

public record InvoiceDocumentDto(
    Long id,
    String documentUuid,
    String originalFilename,
    String contentType,
    Long fileSizeBytes,
    String sha256Hash,
    Integer pageCount,
    DocumentStatus status,
    Long supplierId,
    String supplierName,
    Long purchaseOrderId,
    String poNumber,
    Long invoiceId,
    String uploadedByEmail,
    Instant createdAt,
    Instant updatedAt
) {
    public static InvoiceDocumentDto from(InvoiceDocument doc) {
        return new InvoiceDocumentDto(
            doc.getId(),
            doc.getDocumentUuid(),
            doc.getOriginalFilename(),
            doc.getContentType(),
            doc.getFileSizeBytes(),
            doc.getSha256Hash(),
            doc.getPageCount(),
            doc.getStatus(),
            doc.getSupplier() != null ? doc.getSupplier().getId() : null,
            doc.getSupplier() != null ? doc.getSupplier().getCompanyName() : null,
            doc.getPurchaseOrder() != null ? doc.getPurchaseOrder().getId() : null,
            doc.getPurchaseOrder() != null ? doc.getPurchaseOrder().getPoNumber() : null,
            doc.getInvoiceId(),
            doc.getUploadedBy() != null ? doc.getUploadedBy().getEmail() : null,
            doc.getCreatedAt(),
            doc.getUpdatedAt()
        );
    }
}
