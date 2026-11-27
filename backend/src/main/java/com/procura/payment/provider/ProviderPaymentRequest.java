package com.procura.payment.provider;

import java.math.BigDecimal;

public record ProviderPaymentRequest(
    String paymentReference,
    BigDecimal amount,
    String currency,
    String beneficiaryName,
    String bankName,
    String accountNumberMasked,
    String routingIdentifier,
    String idempotencyKey
) {}
