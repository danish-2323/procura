package com.procura.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateSupplierPaymentProfileRequest(
    @NotNull Long supplierId,
    @NotBlank String beneficiaryName,
    @NotBlank String bankName,
    @NotBlank String accountNumber, // Will be masked securely
    @NotBlank String routingIdentifier,
    String accountType
) {}
