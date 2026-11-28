package com.procura.ai.ocr;

public interface DocumentOcrProvider {
    String getProviderName();
    boolean isAvailable();
    OcrResult processDocument(byte[] documentBytes, String contentType);
}
