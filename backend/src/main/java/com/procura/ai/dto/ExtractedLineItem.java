package com.procura.ai.dto;

import java.math.BigDecimal;

public record ExtractedLineItem(
    ExtractedField<String> description,
    ExtractedField<String> itemCode,
    ExtractedField<String> hsnSac,
    ExtractedField<BigDecimal> quantity,
    ExtractedField<String> unitOfMeasure,
    ExtractedField<BigDecimal> unitPrice,
    ExtractedField<BigDecimal> discount,
    ExtractedField<BigDecimal> taxableAmount,
    ExtractedField<BigDecimal> taxRate,
    ExtractedField<BigDecimal> cgstAmount,
    ExtractedField<BigDecimal> sgstAmount,
    ExtractedField<BigDecimal> igstAmount,
    ExtractedField<BigDecimal> lineTotal
) {}
