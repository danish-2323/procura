package com.procura.ai.domain;

public enum DocumentStatus {
    UPLOADED,
    VALIDATING,
    QUEUED,
    OCR_PROCESSING,
    AI_EXTRACTION,
    VALIDATING_EXTRACTED_DATA,
    EXTRACTED,
    REVIEW_REQUIRED,
    SUBMITTED,
    FAILED
}
