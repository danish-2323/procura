package com.procura.payment.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CreatePaymentRequest(
    @NotNull Long supplierId,
    Long departmentId,
    String paymentMethod,
    LocalDate scheduledDate,
    @NotEmpty List<CreatePaymentAllocationRequest> allocations
) {
    public record CreatePaymentAllocationRequest(
        @NotNull Long invoiceId,
        @NotNull BigDecimal amount
    ) {}
}
