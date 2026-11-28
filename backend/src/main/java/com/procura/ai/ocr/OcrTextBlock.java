package com.procura.ai.ocr;

import java.math.BigDecimal;
import java.util.List;

public record OcrTextBlock(
    String text,
    int pageNumber,
    BigDecimal confidence,
    String boundingBox
) {}
