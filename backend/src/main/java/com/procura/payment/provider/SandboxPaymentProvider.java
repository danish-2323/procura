package com.procura.payment.provider;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class SandboxPaymentProvider implements PaymentProvider {

    // Simulates deterministic responses or duplicate responses based on idempotency keys
    private final ConcurrentHashMap<String, ProviderPaymentResponse> idempotencyStore = new ConcurrentHashMap<>();

    // Test control flag to simulate failure scenarios
    private volatile boolean simulateFailure = false;

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    @Override
    public ProviderPaymentResponse initiatePayment(ProviderPaymentRequest request) {
        log.info("[SANDBOX PAYMENT PROVIDER] Initiating payment for ref: {}, amount: {} {}, idempotencyKey: {}",
            request.paymentReference(), request.amount(), request.currency(), request.idempotencyKey());

        // Idempotency check: if already processed successfully, return stored response.
        // If a previous attempt failed with a retryable error, allow subsequent attempts to re-execute.
        if (idempotencyStore.containsKey(request.idempotencyKey())) {
            ProviderPaymentResponse cached = idempotencyStore.get(request.idempotencyKey());
            if (cached.success() || !cached.isRetryable()) {
                log.info("[SANDBOX PAYMENT PROVIDER] Duplicate terminal request detected for idempotencyKey: {}, returning stored response", request.idempotencyKey());
                return cached;
            }
            log.info("[SANDBOX PAYMENT PROVIDER] Retrying previously failed retryable request for idempotencyKey: {}", request.idempotencyKey());
        }

        if (simulateFailure) {
            log.warn("[SANDBOX PAYMENT PROVIDER] Simulated failure triggered for payment ref: {}", request.paymentReference());
            ProviderPaymentResponse failResp = new ProviderPaymentResponse(
                false,
                null,
                "ERR_BANK_NETWORK_TIMEOUT",
                "Simulated banking network timeout or processing failure",
                true
            );
            idempotencyStore.put(request.idempotencyKey(), failResp);
            return failResp;
        }

        // Successful sandbox transaction
        String providerTxRef = "TXN-SANDBOX-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase();
        ProviderPaymentResponse successResp = new ProviderPaymentResponse(
            true,
            providerTxRef,
            "SUCCESS",
            "Payment successfully settled via Sandbox Payment Network",
            false
        );
        idempotencyStore.put(request.idempotencyKey(), successResp);
        return successResp;
    }

    @Override
    public ProviderPaymentResponse getPaymentStatus(String providerTransactionRef) {
        return new ProviderPaymentResponse(
            true,
            providerTransactionRef,
            "SETTLED",
            "Transaction settled and verified",
            false
        );
    }
}
