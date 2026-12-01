package com.procura.ai.extraction;

import com.procura.ai.dto.StructuredInvoiceData;

public class ManualReviewInvoiceExtractionProvider implements InvoiceExtractionProvider {

    @Override
    public String getProviderName() {
        return "MANUAL_REVIEW";
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public StructuredInvoiceData extractInvoiceData(String ocrText) {
        // Explicit manual route: returns null to indicate no AI extraction is performed.
        // DocumentProcessingPipelineService handles this explicitly without calling InvoiceDataValidationService.
        return null;
    }
}
