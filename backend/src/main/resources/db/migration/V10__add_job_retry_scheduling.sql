-- V10: Phase 7.2 - Job Retry Scheduling, Dual-Identifier Lease Fencing, and Wall-Clock Expiry
-- Introduces next_attempt_at, lease_token, lease_version, and lease_expires_at

ALTER TABLE document_processing_jobs ADD COLUMN IF NOT EXISTS next_attempt_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL;
ALTER TABLE document_processing_jobs ADD COLUMN IF NOT EXISTS lease_token VARCHAR(64);
ALTER TABLE document_processing_jobs ADD COLUMN IF NOT EXISTS lease_version BIGINT DEFAULT 0 NOT NULL;
ALTER TABLE document_processing_jobs ADD COLUMN IF NOT EXISTS lease_expires_at TIMESTAMP WITH TIME ZONE;

-- Composite polling index for atomic eligibility evaluation
CREATE INDEX IF NOT EXISTS idx_doc_job_polling 
    ON document_processing_jobs(stage, next_attempt_at, lease_expires_at);

-- Index for fenced mutations by token and version
CREATE INDEX IF NOT EXISTS idx_doc_job_fencing 
    ON document_processing_jobs(id, lease_token, lease_version);
