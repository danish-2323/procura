package com.procura.ai.exception;

public class ProviderTransientException extends RuntimeException {
    public ProviderTransientException(String message) {
        super(message);
    }
    public ProviderTransientException(String message, Throwable cause) {
        super(message, cause);
    }
}
