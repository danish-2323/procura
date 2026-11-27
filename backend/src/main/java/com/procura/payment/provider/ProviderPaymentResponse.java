package com.procura.payment.provider;

public record ProviderPaymentResponse(
    boolean success,
    String providerTransactionRef,
    String responseCode,
    String message,
    boolean isRetryable
) {}
