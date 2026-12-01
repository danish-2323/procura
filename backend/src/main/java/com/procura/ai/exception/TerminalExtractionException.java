package com.procura.ai.exception;

public class TerminalExtractionException extends RuntimeException {
    public TerminalExtractionException(String message) {
        super(message);
    }
    public TerminalExtractionException(String message, Throwable cause) {
        super(message, cause);
    }
}
