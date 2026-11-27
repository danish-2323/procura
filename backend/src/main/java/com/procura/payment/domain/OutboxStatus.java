package com.procura.payment.domain;

public enum OutboxStatus {
    PENDING,
    CLAIMED,
    COMPLETED,
    FAILED,
    UNCERTAIN
}
