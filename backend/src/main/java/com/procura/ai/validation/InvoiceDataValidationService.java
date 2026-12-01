package com.procura.ai.validation;

import com.procura.ai.dto.ExtractedLineItem;
import com.procura.ai.dto.StructuredInvoiceData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class InvoiceDataValidationService {

    public record ValidationReport(
        String overallStatus, // VALID, WARNING, ERROR, REQUIRES_HUMAN_REVIEW
        List<String> notes,
        BigDecimal averageConfidence
    ) {}

    public ValidationReport validate(StructuredInvoiceData data) {
        List<String> notes = new ArrayList<>();
        boolean hasError = false;
        boolean hasWarning = false;

        if (data == null) {
            return new ValidationReport("ERROR", List.of("No structured data extracted"), BigDecimal.ZERO);
        }

        // 1. Mandatory Header Checks
        if (data.invoiceNumber() == null || data.invoiceNumber().value() == null || data.invoiceNumber().value().isBlank()) {
            notes.add("Missing invoice number");
            hasError = true;
        }

        if (data.invoiceDate() == null || data.invoiceDate().value() == null) {
            notes.add("Missing or invalid invoice date");
            hasError = true;
        }

        if (data.dueDate() != null && data.invoiceDate() != null && data.dueDate().value() != null && data.invoiceDate().value() != null) {
            if (data.dueDate().value().isBefore(data.invoiceDate().value())) {
                notes.add("Due date is earlier than invoice date");
                hasWarning = true;
            }
        }

        // 2. Line Items Checks
        BigDecimal computedSubtotal = BigDecimal.ZERO;
        BigDecimal computedTax = BigDecimal.ZERO;
        boolean hasLineItems = data.lineItems() != null && !data.lineItems().isEmpty();

        if (!hasLineItems) {
            notes.add("Invoice contains no extracted line items");
            hasError = true;
        } else {
            for (int i = 0; i < data.lineItems().size(); i++) {
                ExtractedLineItem item = data.lineItems().get(i);

                if (item.quantity() == null || item.quantity().value() == null || item.quantity().value().compareTo(BigDecimal.ZERO) <= 0) {
                    notes.add("Line item " + (i + 1) + " has invalid/non-positive quantity");
                    hasError = true;
                }

                if (item.unitPrice() == null || item.unitPrice().value() == null || item.unitPrice().value().compareTo(BigDecimal.ZERO) < 0) {
                    notes.add("Line item " + (i + 1) + " has negative unit price");
                    hasError = true;
                }

                if (item.taxableAmount() != null && item.taxableAmount().value() != null) {
                    computedSubtotal = computedSubtotal.add(item.taxableAmount().value());
                } else if (item.quantity() != null && item.unitPrice() != null && item.quantity().value() != null && item.unitPrice().value() != null) {
                    computedSubtotal = computedSubtotal.add(item.quantity().value().multiply(item.unitPrice().value()));
                }

                BigDecimal cgst = (item.cgstAmount() != null && item.cgstAmount().value() != null) ? item.cgstAmount().value() : BigDecimal.ZERO;
                BigDecimal sgst = (item.sgstAmount() != null && item.sgstAmount().value() != null) ? item.sgstAmount().value() : BigDecimal.ZERO;
                BigDecimal igst = (item.igstAmount() != null && item.igstAmount().value() != null) ? item.igstAmount().value() : BigDecimal.ZERO;
                computedTax = computedTax.add(cgst).add(sgst).add(igst);
            }
        }

        // 3. Mandatory Financial Header Totals & Mathematical Reconciliation
        if (data.subtotal() == null || data.subtotal().value() == null) {
            notes.add("Missing extracted subtotal; manual reconciliation required");
            hasWarning = true;
        } else if (hasLineItems &&
                   data.subtotal().value().setScale(2, RoundingMode.HALF_UP).compareTo(computedSubtotal.setScale(2, RoundingMode.HALF_UP)) != 0) {
            notes.add(String.format("Subtotal discrepancy: Extracted %s vs Computed lines %s",
                data.subtotal().value(), computedSubtotal));
            hasWarning = true;
        }

        if (data.totalTax() == null || data.totalTax().value() == null) {
            notes.add("Missing extracted total tax; manual reconciliation required");
            hasWarning = true;
        } else if (hasLineItems && computedTax.compareTo(BigDecimal.ZERO) > 0 &&
                   data.totalTax().value().setScale(2, RoundingMode.HALF_UP).compareTo(computedTax.setScale(2, RoundingMode.HALF_UP)) != 0) {
            notes.add(String.format("Total tax discrepancy: Extracted %s vs Computed lines %s",
                data.totalTax().value(), computedTax));
            hasWarning = true;
        }

        if (data.grandTotal() == null || data.grandTotal().value() == null) {
            notes.add("Missing extracted grand total; manual reconciliation required");
            hasWarning = true;
        } else if (data.grandTotal().value().compareTo(BigDecimal.ZERO) <= 0) {
            notes.add("Grand total must be positive");
            hasError = true;
        } else if (hasLineItems) {
            BigDecimal expectedGrandTotal = computedSubtotal.add(computedTax);
            if (expectedGrandTotal.compareTo(BigDecimal.ZERO) > 0 &&
                data.grandTotal().value().setScale(2, RoundingMode.HALF_UP).compareTo(expectedGrandTotal.setScale(2, RoundingMode.HALF_UP)) != 0) {
                notes.add(String.format("Grand total discrepancy: Extracted %s vs (Subtotal+Tax) %s",
                    data.grandTotal().value(), expectedGrandTotal));
                hasWarning = true;
            }
        }

        // Calculate Average Confidence
        double totalConf = 0.0;
        int count = 0;
        if (data.invoiceNumber() != null && data.invoiceNumber().confidence() != null) { totalConf += data.invoiceNumber().confidence().doubleValue(); count++; }
        if (data.invoiceDate() != null && data.invoiceDate().confidence() != null) { totalConf += data.invoiceDate().confidence().doubleValue(); count++; }
        if (data.grandTotal() != null && data.grandTotal().confidence() != null) { totalConf += data.grandTotal().confidence().doubleValue(); count++; }
        if (data.supplierName() != null && data.supplierName().confidence() != null) { totalConf += data.supplierName().confidence().doubleValue(); count++; }

        BigDecimal avgConf = count > 0 ? BigDecimal.valueOf(totalConf / count).setScale(4, RoundingMode.HALF_UP) : BigDecimal.ZERO;

        String status;
        if (hasError) {
            status = "ERROR";
        } else if (hasWarning || avgConf.compareTo(BigDecimal.valueOf(0.85)) < 0) {
            status = "REQUIRES_HUMAN_REVIEW";
        } else {
            status = "VALID";
        }

        return new ValidationReport(status, notes, avgConf);
    }
}
