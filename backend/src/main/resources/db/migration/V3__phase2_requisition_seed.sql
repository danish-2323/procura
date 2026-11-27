-- Phase 2 Migration: Seed Categories and Default Approval Rules (Idempotent ANSI SQL)

-- 1. Default Categories
INSERT INTO categories (name, description)
SELECT c.name, c.description
FROM (
    VALUES
    ('IT & Hardware', 'Laptops, workstations, servers, and computer peripherals'),
    ('Software & Subscriptions', 'Software licenses, SaaS subscriptions, and cloud tools'),
    ('Office Supplies', 'Stationery, paper, printing supplies, and desk accessories'),
    ('Facilities & Maintenance', 'Office furniture, repair equipment, and HVAC services'),
    ('Professional Services', 'Consulting, legal advisory, and external training')
) AS c(name, description)
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE categories.name = c.name);

-- 2. Default Approval Rules
INSERT INTO approval_rules (min_amount, max_amount, department_id, sequence, approver_role)
SELECT r.min_amount, r.max_amount, r.department_id, r.sequence, r.approver_role
FROM (
    VALUES
    (0.00, 50000.00, CAST(NULL AS BIGINT), 1, 'DEPARTMENT_MANAGER'),
    (50000.01, 500000.00, CAST(NULL AS BIGINT), 1, 'DEPARTMENT_MANAGER'),
    (50000.01, 500000.00, CAST(NULL AS BIGINT), 2, 'FINANCE_MANAGER'),
    (500000.01, 999999999.99, CAST(NULL AS BIGINT), 1, 'DEPARTMENT_MANAGER'),
    (500000.01, 999999999.99, CAST(NULL AS BIGINT), 2, 'FINANCE_MANAGER'),
    (500000.01, 999999999.99, CAST(NULL AS BIGINT), 3, 'DIRECTOR')
) AS r(min_amount, max_amount, department_id, sequence, approver_role)
WHERE NOT EXISTS (
    SELECT 1 FROM approval_rules ar 
    WHERE ar.min_amount = r.min_amount 
      AND ar.max_amount = r.max_amount 
      AND ar.sequence = r.sequence 
      AND ar.approver_role = r.approver_role
      AND ar.department_id IS NULL
);
