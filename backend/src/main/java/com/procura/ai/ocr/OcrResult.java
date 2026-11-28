package com.procura.ai.ocr;

import java.math.BigDecimal;
import java.util.List;

public record OcrResult(
    boolean success,
    String providerName,
    String fullExtractedText,
    List<OcrPage> pages,
    BigDecimal averageConfidence,
    String errorMessage
) {}
