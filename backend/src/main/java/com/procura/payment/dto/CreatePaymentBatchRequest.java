package com.procura.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record CreatePaymentBatchRequest(
    @NotBlank String batchName,
    @NotEmpty List<Long> paymentIds
) {}
