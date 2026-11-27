-- V8: Phase 6.1 Production Hardening
-- Adds Outbox for Payment Execution, Encryption Metadata for Bank Accounts, Approval Configuration, and Stable Payment Idempotency

-- 1. Alter supplier_payment_profiles to add encryption fields
ALTER TABLE supplier_payment_profiles ADD COLUMN IF NOT EXISTS encrypted_account_number TEXT;
ALTER TABLE supplier_payment_profiles ADD COLUMN IF NOT EXISTS encryption_key_id VARCHAR(100);
ALTER TABLE supplier_payment_profiles ADD COLUMN IF NOT EXISTS encryption_iv VARCHAR(100);

-- 2. Alter payments to store stable idempotency key
ALTER TABLE payments ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(100);
CREATE UNIQUE INDEX IF NOT EXISTS uq_payments_idempotency_key ON payments(idempotency_key);

-- Drop unique constraint on payment_attempts.idempotency_key so retries can share the payment instruction's stable key per attempt
ALTER TABLE payment_attempts DROP CONSTRAINT IF EXISTS payment_attempts_idempotency_key_key;
ALTER TABLE payment_attempts ADD CONSTRAINT uq_attempt_payment_number UNIQUE (payment_id, attempt_number);

-- 3. Payment Outbox Table for durable asynchronous execution and transaction boundary isolation
CREATE TABLE payment_outbox (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_reference VARCHAR(100) NOT NULL UNIQUE,
    payment_id BIGINT NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    idempotency_key VARCHAR(100) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING', -- PENDING, CLAIMED, COMPLETED, FAILED, UNCERTAIN
    claimed_by VARCHAR(100),
    claimed_at TIMESTAMP WITH TIME ZONE,
    retry_count INT NOT NULL DEFAULT 0,
    max_retries INT NOT NULL DEFAULT 5,
    last_error TEXT,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_outbox_status_claimed ON payment_outbox(status, claimed_at);
CREATE INDEX idx_outbox_payment ON payment_outbox(payment_id);

-- 4. Payment Approval Policy Rules Table for Configurable Multi-Level Approval
CREATE TABLE payment_approval_policies (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    min_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    max_amount DECIMAL(15,2), -- NULL means unbounded
    approval_level INT NOT NULL, -- 1, 2, 3...
    required_role VARCHAR(50) NOT NULL, -- FINANCE_MANAGER, FINANCE_DIRECTOR, CFO, etc.
    description VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT uq_policy_tier_level UNIQUE (currency, min_amount, approval_level)
);

CREATE INDEX idx_approval_policy_lookup ON payment_approval_policies(currency, min_amount);

-- Seed default approval policy tiers:
-- Tier 1: 0 to 250,000 INR -> Level 1 requires FINANCE_MANAGER
INSERT INTO payment_approval_policies (currency, min_amount, max_amount, approval_level, required_role, description)
VALUES ('INR', 0.00, 250000.00, 1, 'FINANCE_MANAGER', 'Standard disbursements up to 250k');

-- Tier 2: > 250,000 to 500,000 INR -> Level 1 FINANCE_MANAGER, Level 2 FINANCE_DIRECTOR
INSERT INTO payment_approval_policies (currency, min_amount, max_amount, approval_level, required_role, description)
VALUES ('INR', 250000.01, 500000.00, 1, 'FINANCE_MANAGER', 'Mid-tier disbursements: L1 Review');
INSERT INTO payment_approval_policies (currency, min_amount, max_amount, approval_level, required_role, description)
VALUES ('INR', 250000.01, 500000.00, 2, 'FINANCE_DIRECTOR', 'Mid-tier disbursements: L2 Director Approval');

-- Tier 3: > 500,000 INR -> Level 1 FINANCE_MANAGER, Level 2 FINANCE_DIRECTOR, Level 3 CFO
INSERT INTO payment_approval_policies (currency, min_amount, max_amount, approval_level, required_role, description)
VALUES ('INR', 500000.01, NULL, 1, 'FINANCE_MANAGER', 'High-value disbursements: L1 Review');
INSERT INTO payment_approval_policies (currency, min_amount, max_amount, approval_level, required_role, description)
VALUES ('INR', 500000.01, NULL, 2, 'FINANCE_DIRECTOR', 'High-value disbursements: L2 Director Review');
INSERT INTO payment_approval_policies (currency, min_amount, max_amount, approval_level, required_role, description)
VALUES ('INR', 500000.01, NULL, 3, 'CFO', 'High-value disbursements: L3 Executive Approval');

-- Ensure required roles exist in roles table
INSERT INTO roles (name) SELECT 'FINANCE_DIRECTOR' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'FINANCE_DIRECTOR');
INSERT INTO roles (name) SELECT 'CFO' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'CFO');
