package com.procura.ai.extraction;

import com.procura.ai.dto.StructuredInvoiceData;

public interface InvoiceExtractionProvider {
    String getProviderName();
    boolean isAvailable();
    StructuredInvoiceData extractInvoiceData(String ocrText);
}
