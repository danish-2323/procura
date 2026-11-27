package com.procura.payment.domain;

public enum PaymentStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    SCHEDULED,
    PROCESSING,
    PAID,
    FAILED,
    REJECTED,
    CANCELLED
}
