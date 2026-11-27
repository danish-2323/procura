package com.procura.invoice.domain;

public enum InvoiceStatus {
    UPLOADED,
    EXTRACTED,
    MATCHING,
    MATCHED,
    DISCREPANCY,
    APPROVED,
    READY_FOR_PAYMENT,
    PARTIALLY_PAID,
    PAID
}
