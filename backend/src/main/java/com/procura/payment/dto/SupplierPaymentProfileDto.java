package com.procura.payment.dto;

import com.procura.payment.domain.SupplierPaymentProfile;

import java.time.Instant;

public record SupplierPaymentProfileDto(
    Long id,
    Long supplierId,
    String supplierName,
    String beneficiaryName,
    String bankName,
    String accountNumberMasked,
    String routingIdentifier,
    String accountType,
    Boolean isVerified,
    String verifiedByName,
    Instant verifiedAt
) {
    public static SupplierPaymentProfileDto from(SupplierPaymentProfile p) {
        return new SupplierPaymentProfileDto(
            p.getId(),
            p.getSupplier().getId(),
            p.getSupplier().getCompanyName(),
            p.getBeneficiaryName(),
            p.getBankName(),
            p.getAccountNumberMasked(),
            p.getRoutingIdentifier(),
            p.getAccountType(),
            p.getIsVerified(),
            p.getVerifiedBy() != null ? p.getVerifiedBy().getFullName() : null,
            p.getVerifiedAt()
        );
    }
}
