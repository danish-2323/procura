package com.procura.payment.domain;

public enum PaymentBatchStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    PROCESSING,
    COMPLETED,
    PARTIALLY_FAILED,
    REJECTED
}
