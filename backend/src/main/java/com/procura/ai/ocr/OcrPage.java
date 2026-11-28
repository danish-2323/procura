package com.procura.ai.ocr;

import java.util.List;

public record OcrPage(
    int pageNumber,
    String fullText,
    List<OcrTextBlock> blocks
) {}
