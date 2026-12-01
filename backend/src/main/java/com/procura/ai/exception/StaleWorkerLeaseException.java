package com.procura.ai.exception;

public class StaleWorkerLeaseException extends RuntimeException {
    public StaleWorkerLeaseException(String message) {
        super(message);
    }
}
