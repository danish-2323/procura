-- V4: Phase 3 Sourcing, Supplier Management, RFQ, Quotations & Awards Seed
-- Ensures additional realistic suppliers, RFQ criteria config, and baseline evaluation data

-- 1. Insert seed suppliers (VERIFIED and PENDING) if not present
INSERT INTO suppliers (company_name, email, tax_id, verification_status, blacklisted, rating_avg)
SELECT 'Dell Technologies India Pvt Ltd', 'supplier.dell@procura.local', '29AABCD1234E1Z1', 'VERIFIED', false, 4.80
WHERE NOT EXISTS (SELECT 1 FROM suppliers WHERE email = 'supplier.dell@procura.local');

INSERT INTO suppliers (company_name, email, tax_id, verification_status, blacklisted, rating_avg)
SELECT 'Lenovo Global Technology India', 'supplier.lenovo@procura.local', '29AABCL5678F1Z2', 'VERIFIED', false, 4.50
WHERE NOT EXISTS (SELECT 1 FROM suppliers WHERE email = 'supplier.lenovo@procura.local');

INSERT INTO suppliers (company_name, email, tax_id, verification_status, blacklisted, rating_avg)
SELECT 'HP Enterprise Solutions Ltd', 'supplier.hp@procura.local', '29AABCH9012G1Z3', 'VERIFIED', false, 4.30
WHERE NOT EXISTS (SELECT 1 FROM suppliers WHERE email = 'supplier.hp@procura.local');

INSERT INTO suppliers (company_name, email, tax_id, verification_status, blacklisted, rating_avg)
SELECT 'Apex Office Supplies & Tech', 'supplier.apex@procura.local', '29AABCA3456H1Z4', 'PENDING', false, 0.00
WHERE NOT EXISTS (SELECT 1 FROM suppliers WHERE email = 'supplier.apex@procura.local');

INSERT INTO suppliers (company_name, email, tax_id, verification_status, blacklisted, rating_avg)
SELECT 'Suspended Vendor Networks', 'supplier.blacklisted@procura.local', '29AABCS7890J1Z5', 'RESTRICTED', true, 1.20
WHERE NOT EXISTS (SELECT 1 FROM suppliers WHERE email = 'supplier.blacklisted@procura.local');

-- 2. Link supplier user (supplier.dell@procura.local) to Dell Technologies supplier
INSERT INTO supplier_users (supplier_id, user_id)
SELECT s.id, u.id
FROM suppliers s, users u
WHERE s.email = 'supplier.dell@procura.local'
  AND u.email = 'supplier.dell@procura.local'
  AND NOT EXISTS (
      SELECT 1 FROM supplier_users su WHERE su.supplier_id = s.id OR su.user_id = u.id
  );

-- 3. Seed initial mandatory supplier document for Dell (Valid GST certificate)
INSERT INTO supplier_documents (supplier_id, type, storage_key, expires_on, verification_status, created_at)
SELECT s.id, 'GST_CERTIFICATE', 'docs/suppliers/dell_gst_cert.pdf', CURRENT_DATE + 365, 'VERIFIED', CURRENT_TIMESTAMP
FROM suppliers s
WHERE s.email = 'supplier.dell@procura.local'
  AND NOT EXISTS (
      SELECT 1 FROM supplier_documents sd WHERE sd.supplier_id = s.id AND sd.type = 'GST_CERTIFICATE'
  );

-- 4. Seed evaluation weight settings in config_settings if not present
INSERT INTO config_settings (setting_key, setting_value, description)
SELECT 'EVALUATION_WEIGHT_PRICE', '0.50', 'Weight for price scoring in RFQ quotation evaluation (0.0 to 1.0)'
WHERE NOT EXISTS (SELECT 1 FROM config_settings WHERE setting_key = 'EVALUATION_WEIGHT_PRICE');

INSERT INTO config_settings (setting_key, setting_value, description)
SELECT 'EVALUATION_WEIGHT_DELIVERY', '0.30', 'Weight for delivery lead time scoring in RFQ quotation evaluation (0.0 to 1.0)'
WHERE NOT EXISTS (SELECT 1 FROM config_settings WHERE setting_key = 'EVALUATION_WEIGHT_DELIVERY');

INSERT INTO config_settings (setting_key, setting_value, description)
SELECT 'EVALUATION_WEIGHT_QUALITY', '0.20', 'Weight for quality/supplier rating scoring in RFQ quotation evaluation (0.0 to 1.0)'
WHERE NOT EXISTS (SELECT 1 FROM config_settings WHERE setting_key = 'EVALUATION_WEIGHT_QUALITY');
