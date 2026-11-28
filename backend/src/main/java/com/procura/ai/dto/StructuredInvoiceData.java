package com.procura.ai.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record StructuredInvoiceData(
    ExtractedField<String> supplierName,
    ExtractedField<String> supplierGstin,
    ExtractedField<String> supplierAddress,
    ExtractedField<String> invoiceNumber,
    ExtractedField<LocalDate> invoiceDate,
    ExtractedField<LocalDate> dueDate,
    ExtractedField<String> poReference,
    ExtractedField<String> currency,
    ExtractedField<String> paymentTerms,
    ExtractedField<String> billingAddress,
    ExtractedField<String> shippingAddress,
    List<ExtractedLineItem> lineItems,
    ExtractedField<BigDecimal> subtotal,
    ExtractedField<BigDecimal> totalTax,
    ExtractedField<BigDecimal> grandTotal,
    ExtractedField<String> notes,
    // Bank info extracted for visual comparison only - never automatically used to update profile
    ExtractedField<String> extractedBankAccount
) {}
