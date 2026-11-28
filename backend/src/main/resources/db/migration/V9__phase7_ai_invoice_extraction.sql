-- V9: Phase 7 AI-Powered Invoice Document Extraction & OCR Pipeline
-- Creates tables for storing invoice documents, processing jobs, extraction results, and human reviews.

CREATE TABLE IF NOT EXISTS invoice_documents (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_uuid VARCHAR(64) NOT NULL UNIQUE,
    original_filename VARCHAR(255) NOT NULL,
    storage_path VARCHAR(512) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    sha256_hash VARCHAR(64) NOT NULL,
    page_count INT NOT NULL DEFAULT 1,
    status VARCHAR(50) NOT NULL DEFAULT 'UPLOADED', -- UPLOADED, VALIDATING, QUEUED, OCR_PROCESSING, AI_EXTRACTION, VALIDATING_EXTRACTED_DATA, EXTRACTED, REVIEW_REQUIRED, SUBMITTED, FAILED
    supplier_id BIGINT REFERENCES suppliers(id) ON DELETE SET NULL,
    purchase_order_id BIGINT REFERENCES purchase_orders(id) ON DELETE SET NULL,
    invoice_id BIGINT REFERENCES invoices(id) ON DELETE SET NULL,
    uploaded_by BIGINT NOT NULL REFERENCES users(id),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_inv_doc_status ON invoice_documents(status);
CREATE INDEX IF NOT EXISTS idx_inv_doc_hash ON invoice_documents(sha256_hash);
CREATE INDEX IF NOT EXISTS idx_inv_doc_supplier ON invoice_documents(supplier_id);
CREATE INDEX IF NOT EXISTS idx_inv_doc_po ON invoice_documents(purchase_order_id);

CREATE TABLE IF NOT EXISTS document_processing_jobs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    job_uuid VARCHAR(64) NOT NULL UNIQUE,
    document_id BIGINT NOT NULL REFERENCES invoice_documents(id) ON DELETE CASCADE,
    stage VARCHAR(50) NOT NULL DEFAULT 'QUEUED', -- QUEUED, OCR_PROCESSING, AI_EXTRACTION, COMPLETED, FAILED
    ocr_provider VARCHAR(50) NOT NULL DEFAULT 'DEV_MOCK_OCR',
    ai_provider VARCHAR(50) NOT NULL DEFAULT 'DEV_MOCK_AI',
    model_version VARCHAR(100),
    claimed_by VARCHAR(100),
    claimed_at TIMESTAMP WITH TIME ZONE,
    retry_count INT NOT NULL DEFAULT 0,
    max_retries INT NOT NULL DEFAULT 3,
    error_message TEXT,
    started_at TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_doc_job_stage ON document_processing_jobs(stage, claimed_at);
CREATE INDEX IF NOT EXISTS idx_doc_job_doc ON document_processing_jobs(document_id);

CREATE TABLE IF NOT EXISTS document_extraction_results (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id BIGINT NOT NULL UNIQUE REFERENCES invoice_documents(id) ON DELETE CASCADE,
    job_id BIGINT REFERENCES document_processing_jobs(id) ON DELETE SET NULL,
    raw_ocr_text TEXT,
    extracted_json TEXT NOT NULL,
    overall_confidence DECIMAL(5,4) NOT NULL DEFAULT 0.0000,
    validation_status VARCHAR(50) NOT NULL DEFAULT 'REQUIRES_HUMAN_REVIEW', -- VALID, WARNING, ERROR, REQUIRES_HUMAN_REVIEW
    validation_notes TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_doc_ext_doc ON document_extraction_results(document_id);

CREATE TABLE IF NOT EXISTS invoice_extraction_reviews (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id BIGINT NOT NULL REFERENCES invoice_documents(id) ON DELETE CASCADE,
    reviewed_by BIGINT NOT NULL REFERENCES users(id),
    original_extracted_json TEXT NOT NULL,
    corrected_json TEXT NOT NULL,
    review_action VARCHAR(50) NOT NULL, -- DRAFT_SAVED, CONFIRMED, REJECTED, REPROCESS_REQUESTED, SUBMITTED
    reviewer_notes TEXT,
    reviewed_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_doc_review_doc ON invoice_extraction_reviews(document_id);
