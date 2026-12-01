package com.procura.ai.validation;

import com.procura.ai.dto.ExtractedField;
import com.procura.ai.dto.ExtractedLineItem;
import com.procura.ai.dto.StructuredInvoiceData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InvoiceDataValidationServiceTest {

    private final InvoiceDataValidationService validationService = new InvoiceDataValidationService();

    private StructuredInvoiceData buildData(BigDecimal subtotal, BigDecimal totalTax, BigDecimal grandTotal) {
        return new StructuredInvoiceData(
            ExtractedField.of("Acme Corp", 0.95, 1, ""),
            ExtractedField.of("29ABCDE1234F1Z5", 0.95, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            ExtractedField.of("INV-100", 0.95, 1, ""),
            ExtractedField.of(LocalDate.of(2026, 3, 31), 0.95, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            ExtractedField.of("INR", 0.95, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            ExtractedField.of(null, 0.90, 1, ""),
            List.of(new ExtractedLineItem(
                ExtractedField.of("Widget", 0.95, 1, ""),
                ExtractedField.of(null, 0.90, 1, ""),
                ExtractedField.of(null, 0.90, 1, ""),
                ExtractedField.of(BigDecimal.ONE, 0.95, 1, ""),
                ExtractedField.of(null, 0.90, 1, ""),
                ExtractedField.of(new BigDecimal("100.00"), 0.95, 1, ""),
                ExtractedField.of(null, 0.90, 1, ""),
                ExtractedField.of(new BigDecimal("100.00"), 0.95, 1, ""),
                ExtractedField.of(new BigDecimal("18.00"), 0.90, 1, ""),
                ExtractedField.of(new BigDecimal("9.00"), 0.90, 1, ""),
                ExtractedField.of(new BigDecimal("9.00"), 0.90, 1, ""),
                ExtractedField.of(BigDecimal.ZERO, 0.90, 1, ""),
                ExtractedField.of(new BigDecimal("118.00"), 0.95, 1, "")
            )),
            ExtractedField.of(subtotal, 0.95, 1, ""),
            ExtractedField.of(totalTax, 0.95, 1, ""),
            ExtractedField.of(grandTotal, 0.95, 1, ""),
            ExtractedField.of(null, 0.80, 1, ""),
            ExtractedField.of(null, 0.90, 1, "")
        );
    }

    @Test
    @DisplayName("Missing subtotal, totalTax, or grandTotal requires human review and cannot return VALID")
    void shouldRequireHumanReviewWhenFinancialTotalsMissing() {
        var missingGrandTotal = validationService.validate(buildData(new BigDecimal("100.00"), new BigDecimal("18.00"), null));
        assertThat(missingGrandTotal.overallStatus()).isEqualTo("REQUIRES_HUMAN_REVIEW");
        assertThat(missingGrandTotal.notes()).anyMatch(n -> n.contains("Missing extracted grand total"));

        var missingSubtotal = validationService.validate(buildData(null, new BigDecimal("18.00"), new BigDecimal("118.00")));
        assertThat(missingSubtotal.overallStatus()).isEqualTo("REQUIRES_HUMAN_REVIEW");
        assertThat(missingSubtotal.notes()).anyMatch(n -> n.contains("Missing extracted subtotal"));

        var missingTax = validationService.validate(buildData(new BigDecimal("100.00"), null, new BigDecimal("118.00")));
        assertThat(missingTax.overallStatus()).isEqualTo("REQUIRES_HUMAN_REVIEW");
        assertThat(missingTax.notes()).anyMatch(n -> n.contains("Missing extracted total tax"));
    }

    @Test
    @DisplayName("Complete and reconciling financial totals pass validation as VALID")
    void shouldReturnValidWhenAllTotalsReconcile() {
        var report = validationService.validate(buildData(new BigDecimal("100.00"), new BigDecimal("18.00"), new BigDecimal("118.00")));
        assertThat(report.overallStatus()).isEqualTo("VALID");
        assertThat(report.notes()).isEmpty();
    }
}
