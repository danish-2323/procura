package com.procura.payment.provider;

public interface PaymentProvider {
    ProviderPaymentResponse initiatePayment(ProviderPaymentRequest request);
    ProviderPaymentResponse getPaymentStatus(String providerTransactionRef);
}
