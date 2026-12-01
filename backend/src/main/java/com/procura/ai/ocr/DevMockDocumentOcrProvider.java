package com.procura.ai.ocr;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * DevMockDocumentOcrProvider
 * Deterministic OCR provider for tests, local offline development, and fallback.
 * Strictly restricted to non-production environments (dev, test, local).
 */
@Slf4j
@Component
@Profile("!prod")
@ConditionalOnProperty(name = "app.ai.ocr-provider", havingValue = "mock", matchIfMissing = true)
public class DevMockDocumentOcrProvider implements DocumentOcrProvider {

    @Override
    public String getProviderName() {
        return "DEV_MOCK_OCR";
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public OcrResult processDocument(byte[] documentBytes, String contentType) {
        log.info("[OCR PROVIDER: {}] Processing document of size {} bytes, type: {}", getProviderName(), documentBytes.length, contentType);

        String textCandidate;
        if (contentType != null && (contentType.contains("text") || contentType.contains("json"))) {
            textCandidate = new String(documentBytes, StandardCharsets.UTF_8);
        } else {
            // Simulated realistic invoice text extraction
            textCandidate = """
                TAX INVOICE
                Supplier: Fortified Hardware Corp
                GSTIN: 27AAAAA0000A1Z5
                Address: 42 Industrial Hub, Pune, Maharashtra 411001

                Invoice No: INV-2026-9042
                Invoice Date: 2026-11-20
                Due Date: 2026-12-20
                PO Reference: PO-2026-001
                Currency: INR
                Payment Terms: Net 30

                Billing Address: Procura Enterprise HQ, Bangalore
                Shipping Address: Central Warehouse 1, Bangalore

                Items:
                1. High-Throughput Core | HSN: 8471 | Qty: 2 | Rate: 50000.00 | Tax: 18% | Total: 118000.00
                2. Server Mounting Rails | HSN: 7326 | Qty: 5 | Rate: 2000.00 | Tax: 18% | Total: 11800.00

                Subtotal: 110000.00
                Total Tax: 19800.00
                Grand Total: 129800.00

                Bank Name: HDFC Bank Ltd
                Account No: 123456789012
                IFSC: HDFC0001234
                """;
        }

        OcrTextBlock block = new OcrTextBlock(textCandidate, 1, BigDecimal.valueOf(0.98), "0,0,100,100");
        OcrPage page = new OcrPage(1, textCandidate, List.of(block));

        return new OcrResult(
            true,
            getProviderName(),
            textCandidate,
            List.of(page),
            BigDecimal.valueOf(0.98),
            null
        );
    }
}
