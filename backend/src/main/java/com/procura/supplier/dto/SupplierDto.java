package com.procura.supplier.dto;

import com.procura.supplier.domain.SupplierStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Builder
public class SupplierDto {
    private Long id;
    private String companyName;
    private String email;
    private String taxId;
    private SupplierStatus verificationStatus;
    private Boolean blacklisted;
    private BigDecimal ratingAvg;
    private Instant createdAt;
    private Instant updatedAt;
    private List<SupplierDocumentDto> documents;
}
