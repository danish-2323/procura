package com.procura.ai.dto;

import java.math.BigDecimal;

public record ExtractedField<T>(
    T value,
    BigDecimal confidence,
    Integer page,
    String sourceText,
    String status // VALID, WARNING, ERROR, REQUIRES_REVIEW
) {
    public static <T> ExtractedField<T> of(T val, double conf, int page, String text) {
        return new ExtractedField<>(val, BigDecimal.valueOf(conf), page, text, conf >= 0.85 ? "VALID" : "REQUIRES_REVIEW");
    }
}
