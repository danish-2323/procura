-- V6: Phase 5 Invoice Lifecycle, Three-Way Matching & Discrepancy Overrides
-- Creates discrepancy tracking and finance override structures, ensures baseline test seed data

-- 1. Create invoice_match_discrepancies table
CREATE TABLE invoice_match_discrepancies (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    invoice_id BIGINT NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    invoice_item_id BIGINT REFERENCES invoice_items(id) ON DELETE CASCADE,
    discrepancy_type VARCHAR(50) NOT NULL, -- PRICE_VARIANCE, QUANTITY_VARIANCE, UNRECEIVED_GOODS, etc.
    expected_value VARCHAR(100) NOT NULL,
    actual_value VARCHAR(100) NOT NULL,
    variance_amount DECIMAL(15,2),
    reason TEXT NOT NULL,
    is_resolved BOOLEAN NOT NULL DEFAULT false,
    resolution_justification TEXT,
    resolved_by BIGINT REFERENCES users(id),
    resolved_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

CREATE INDEX idx_discrepancies_invoice ON invoice_match_discrepancies(invoice_id);
CREATE INDEX idx_discrepancies_resolved ON invoice_match_discrepancies(is_resolved);

-- 2. Create duplicate_invoice_queue table for 30-day duplicate monitoring (BR-14)
CREATE TABLE duplicate_invoice_queue (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_id BIGINT NOT NULL REFERENCES suppliers(id),
    normalized_invoice_number VARCHAR(100) NOT NULL,
    attempted_po_id BIGINT REFERENCES purchase_orders(id),
    attempted_amount DECIMAL(15,2),
    detected_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_REVIEW', -- PENDING_REVIEW, DISMISSED, BLOCKED
    notes TEXT
);

CREATE INDEX idx_dup_queue_supplier_num ON duplicate_invoice_queue(supplier_id, normalized_invoice_number);
