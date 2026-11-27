package com.procura.supplier.dto;

import com.procura.supplier.domain.DocumentVerificationStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.time.LocalDate;

@Data
@Builder
public class SupplierDocumentDto {
    private Long id;
    private Long supplierId;
    private String type;
    private String storageKey;
    private LocalDate expiresOn;
    private DocumentVerificationStatus verificationStatus;
    private Long verifiedBy;
    private Instant verifiedAt;
    private Instant createdAt;
}
