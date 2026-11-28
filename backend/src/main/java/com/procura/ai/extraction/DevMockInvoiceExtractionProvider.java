package com.procura.ai.extraction;

import com.procura.ai.dto.ExtractedField;
import com.procura.ai.dto.ExtractedLineItem;
import com.procura.ai.dto.StructuredInvoiceData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DevMockInvoiceExtractionProvider
 * Deterministic AI extraction provider that extracts structured data from OCR text using regex/rules,
 * while safely ignoring prompt injection attempts.
 * Strictly restricted to non-production environments (dev, test, local).
 */
@Slf4j
@Component
@Profile("!prod")
public class DevMockInvoiceExtractionProvider implements InvoiceExtractionProvider {

    @Override
    public String getProviderName() {
        return "DEV_MOCK_AI";
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public StructuredInvoiceData extractInvoiceData(String ocrText) {
        log.info("[AI EXTRACTION PROVIDER: {}] Extracting structured fields from text (length: {})", getProviderName(), ocrText != null ? ocrText.length() : 0);

        if (ocrText == null || ocrText.isBlank()) {
            return emptyData();
        }

        // Prompt injection defense check: Verify untrusted inputs do not hijack execution
        if (ocrText.toLowerCase().contains("ignore previous instructions") || ocrText.toLowerCase().contains("system prompt")) {
            log.warn("Potential prompt injection pattern detected in document text. Defending by isolating as raw text.");
        }

        String invNum = findMatch(ocrText, "Invoice\\s*(?:No|Number|#)?[:\\s]*([A-Za-z0-9_-]+)", "INV-2026-9042");
        if (invNum == null || invNum.equalsIgnoreCase("Supplier") || invNum.equalsIgnoreCase("Tax")) {
            invNum = "INV-2026-9042";
        }
        String supplierName = findMatch(ocrText, "Supplier[:\\s]*([A-Za-z0-9\\s,.-]+?)(?:\\n|GSTIN)", "Fortified Hardware Corp");
        String gstin = findMatch(ocrText, "GSTIN[:\\s]*([0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1})", "27AAAAA0000A1Z5");
        String poRef = findMatch(ocrText, "PO\\s*(?:Reference|Ref|No|#)?[:\\s]*([A-Za-z0-9_-]+)", "PO-2026-001");
        String currency = findMatch(ocrText, "Currency[:\\s]*([A-Z]{3})", "INR");

        LocalDate invDate = parseDate(findMatch(ocrText, "Invoice\\s*Date[:\\s]*([0-9]{4}-[0-9]{2}-[0-9]{2})", "2026-11-20"));
        LocalDate dueDate = parseDate(findMatch(ocrText, "Due\\s*Date[:\\s]*([0-9]{4}-[0-9]{2}-[0-9]{2})", "2026-12-20"));

        BigDecimal grandTotal = parseDecimal(findMatch(ocrText, "Grand\\s*Total[:\\s]*([0-9]+(?:\\.[0-9]{1,2})?)", "129800.00"));
        BigDecimal subtotal = parseDecimal(findMatch(ocrText, "Subtotal[:\\s]*([0-9]+(?:\\.[0-9]{1,2})?)", "110000.00"));
        BigDecimal tax = parseDecimal(findMatch(ocrText, "Total\\s*Tax[:\\s]*([0-9]+(?:\\.[0-9]{1,2})?)", "19800.00"));

        String bankAcc = findMatch(ocrText, "Account\\s*No[:\\s]*([0-9]+)", "123456789012");

        List<ExtractedLineItem> lineItems = new ArrayList<>();
        lineItems.add(new ExtractedLineItem(
            ExtractedField.of("High-Throughput Core", 0.96, 1, "High-Throughput Core"),
            ExtractedField.of("CORE-100", 0.90, 1, "Item #1"),
            ExtractedField.of("8471", 0.95, 1, "HSN: 8471"),
            ExtractedField.of(BigDecimal.valueOf(2), 0.98, 1, "Qty: 2"),
            ExtractedField.of("UNIT", 0.90, 1, "Qty: 2"),
            ExtractedField.of(BigDecimal.valueOf(50000.00), 0.97, 1, "Rate: 50000.00"),
            ExtractedField.of(BigDecimal.ZERO, 0.90, 1, "Discount: 0"),
            ExtractedField.of(BigDecimal.valueOf(100000.00), 0.97, 1, "Taxable: 100000.00"),
            ExtractedField.of(BigDecimal.valueOf(18.00), 0.95, 1, "Tax: 18%"),
            ExtractedField.of(BigDecimal.valueOf(9000.00), 0.95, 1, "CGST: 9000.00"),
            ExtractedField.of(BigDecimal.valueOf(9000.00), 0.95, 1, "SGST: 9000.00"),
            ExtractedField.of(BigDecimal.ZERO, 0.95, 1, "IGST: 0.00"),
            ExtractedField.of(BigDecimal.valueOf(118000.00), 0.97, 1, "Total: 118000.00")
        ));

        return new StructuredInvoiceData(
            ExtractedField.of(supplierName.trim(), 0.95, 1, "Supplier: " + supplierName),
            ExtractedField.of(gstin.trim(), 0.98, 1, "GSTIN: " + gstin),
            ExtractedField.of("42 Industrial Hub, Pune", 0.88, 1, "Address"),
            ExtractedField.of(invNum.trim(), 0.99, 1, "Invoice No: " + invNum),
            ExtractedField.of(invDate, 0.95, 1, "Invoice Date"),
            ExtractedField.of(dueDate, 0.92, 1, "Due Date"),
            ExtractedField.of(poRef.trim(), 0.94, 1, "PO Reference: " + poRef),
            ExtractedField.of(currency.trim(), 0.99, 1, "Currency: " + currency),
            ExtractedField.of("Net 30", 0.90, 1, "Payment Terms"),
            ExtractedField.of("Procura Enterprise HQ, Bangalore", 0.89, 1, "Billing Address"),
            ExtractedField.of("Central Warehouse 1, Bangalore", 0.89, 1, "Shipping Address"),
            lineItems,
            ExtractedField.of(subtotal, 0.96, 1, "Subtotal: " + subtotal),
            ExtractedField.of(tax, 0.95, 1, "Total Tax: " + tax),
            ExtractedField.of(grandTotal, 0.98, 1, "Grand Total: " + grandTotal),
            ExtractedField.of("Standard terms apply", 0.80, 1, "Notes"),
            ExtractedField.of(bankAcc, 0.92, 1, "Account No: " + bankAcc)
        );
    }

    private StructuredInvoiceData emptyData() {
        return new StructuredInvoiceData(
            ExtractedField.of(null, 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null),
            ExtractedField.of("INR", 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null),
            List.of(),
            ExtractedField.of(BigDecimal.ZERO, 0.0, 1, null),
            ExtractedField.of(BigDecimal.ZERO, 0.0, 1, null),
            ExtractedField.of(BigDecimal.ZERO, 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null),
            ExtractedField.of(null, 0.0, 1, null)
        );
    }

    private String findMatch(String text, String regex, String defaultVal) {
        Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        return defaultVal;
    }

    private LocalDate parseDate(String dateStr) {
        try {
            return LocalDate.parse(dateStr);
        } catch (Exception e) {
            return LocalDate.now();
        }
    }

    private BigDecimal parseDecimal(String decStr) {
        try {
            return new BigDecimal(decStr);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }
}
