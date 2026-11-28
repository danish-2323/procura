package com.procura.ai.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record DocumentExtractionResultDto(
    Long id,
    Long documentId,
    String rawOcrText,
    String extractedJson,
    StructuredInvoiceData structuredData,
    BigDecimal overallConfidence,
    String validationStatus,
    String validationNotes,
    Instant createdAt,
    Instant updatedAt
) {}
