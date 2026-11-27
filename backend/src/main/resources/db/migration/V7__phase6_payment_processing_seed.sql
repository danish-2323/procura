-- V7: Phase 6 Accounts Payable, Payment Lifecycle, Batches, Remittances & Reconciliation
-- Creates payment processing structures and extends invoice status

-- 1. Create supplier_payment_profiles table
CREATE TABLE supplier_payment_profiles (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_id BIGINT NOT NULL REFERENCES suppliers(id) ON DELETE CASCADE,
    beneficiary_name VARCHAR(255) NOT NULL,
    bank_name VARCHAR(255) NOT NULL,
    account_number_masked VARCHAR(50) NOT NULL,
    routing_identifier VARCHAR(50) NOT NULL, -- IFSC / SWIFT / Routing Code
    account_type VARCHAR(50) NOT NULL DEFAULT 'CURRENT', -- CURRENT, SAVINGS
    is_verified BOOLEAN NOT NULL DEFAULT false,
    verified_by BIGINT REFERENCES users(id),
    verified_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT uq_supplier_profile UNIQUE (supplier_id)
);

CREATE INDEX idx_payment_profile_supplier ON supplier_payment_profiles(supplier_id);

-- 2. Create payment_batches table
CREATE TABLE payment_batches (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    batch_reference VARCHAR(100) NOT NULL UNIQUE,
    batch_name VARCHAR(255) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'DRAFT', -- DRAFT, PENDING_APPROVAL, APPROVED, PROCESSING, COMPLETED, PARTIALLY_FAILED, REJECTED
    total_amount DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    created_by BIGINT NOT NULL REFERENCES users(id),
    approved_by BIGINT REFERENCES users(id),
    approved_at TIMESTAMP WITH TIME ZONE,
    executed_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX idx_payment_batches_status ON payment_batches(status);

-- 3. Create payments table
CREATE TABLE payments (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_reference VARCHAR(100) NOT NULL UNIQUE,
    batch_id BIGINT REFERENCES payment_batches(id),
    supplier_id BIGINT NOT NULL REFERENCES suppliers(id),
    department_id BIGINT REFERENCES departments(id),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    amount DECIMAL(15,2) NOT NULL,
    payment_method VARCHAR(50) NOT NULL DEFAULT 'NEFT', -- NEFT, RTGS, IMPS, ACH, WIRE
    status VARCHAR(50) NOT NULL DEFAULT 'DRAFT', -- DRAFT, PENDING_APPROVAL, APPROVED, SCHEDULED, PROCESSING, PAID, FAILED, REJECTED, CANCELLED
    scheduled_date DATE,
    initiated_at TIMESTAMP WITH TIME ZONE,
    executed_at TIMESTAMP WITH TIME ZONE,
    provider_transaction_ref VARCHAR(100),
    failure_reason TEXT,
    retry_count INT NOT NULL DEFAULT 0,
    created_by BIGINT NOT NULL REFERENCES users(id),
    approved_by BIGINT REFERENCES users(id),
    approved_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_payments_supplier ON payments(supplier_id);
CREATE INDEX idx_payments_status ON payments(status);
CREATE INDEX idx_payments_batch ON payments(batch_id);

-- 4. Create payment_allocations table
CREATE TABLE payment_allocations (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id BIGINT NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    invoice_id BIGINT NOT NULL REFERENCES invoices(id),
    allocated_amount DECIMAL(15,2) NOT NULL,
    allocation_status VARCHAR(50) NOT NULL DEFAULT 'ALLOCATED', -- ALLOCATED, SETTLED, REVERSED
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT uq_payment_invoice_alloc UNIQUE (payment_id, invoice_id)
);

CREATE INDEX idx_alloc_payment ON payment_allocations(payment_id);
CREATE INDEX idx_alloc_invoice ON payment_allocations(invoice_id);

-- 5. Create payment_approvals table (multi-level audit)
CREATE TABLE payment_approvals (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id BIGINT NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    approver_id BIGINT NOT NULL REFERENCES users(id),
    decision VARCHAR(50) NOT NULL, -- APPROVED, REJECTED
    comments TEXT,
    sequence INT NOT NULL DEFAULT 1,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX idx_payment_approvals_payment ON payment_approvals(payment_id);

-- 6. Create payment_attempts table (idempotent execution log)
CREATE TABLE payment_attempts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payment_id BIGINT NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    attempt_number INT NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    provider_reference VARCHAR(100),
    status VARCHAR(50) NOT NULL, -- SUCCESS, FAILED, PENDING
    response_code VARCHAR(50),
    sanitized_response TEXT,
    attempted_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX idx_payment_attempts_payment ON payment_attempts(payment_id);

-- 7. Create remittance_advices table
CREATE TABLE remittance_advices (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    remittance_reference VARCHAR(100) NOT NULL UNIQUE,
    payment_id BIGINT NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    supplier_id BIGINT NOT NULL REFERENCES suppliers(id),
    recipient_email VARCHAR(255) NOT NULL,
    delivery_status VARCHAR(50) NOT NULL DEFAULT 'SENT', -- PENDING, SENT, FAILED
    delivery_notes TEXT,
    sent_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX idx_remittance_supplier ON remittance_advices(supplier_id);
CREATE INDEX idx_remittance_payment ON remittance_advices(payment_id);
