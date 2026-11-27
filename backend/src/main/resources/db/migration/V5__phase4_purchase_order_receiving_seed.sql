-- V5: Phase 4 Purchase Order, Receiving & Inventory Intake Seed
-- Adds baseline items, default tolerance setting if not present, and sample data for PO/receiving testing

-- 1. Ensure PRICE_TOLERANCE_PERCENTAGE and QUANTITY_TOLERANCE_PERCENTAGE exist in config_settings
INSERT INTO config_settings (setting_key, setting_value, description)
SELECT 'PRICE_TOLERANCE_PERCENTAGE', '2.0', 'Allowed price variance percentage for PO vs Requisition / 3-way matching'
WHERE NOT EXISTS (SELECT 1 FROM config_settings WHERE setting_key = 'PRICE_TOLERANCE_PERCENTAGE');

INSERT INTO config_settings (setting_key, setting_value, description)
SELECT 'QUANTITY_TOLERANCE_PERCENTAGE', '0.0', 'Allowed quantity variance percentage for PO vs Requisition / 3-way matching'
WHERE NOT EXISTS (SELECT 1 FROM config_settings WHERE setting_key = 'QUANTITY_TOLERANCE_PERCENTAGE');

-- 2. Seed catalog items if not present
INSERT INTO catalog_items (category_id, name, description, estimated_price, currency, is_active)
SELECT c.id, 'Standard Ergonomic Laptop', 'High performance developer work laptop', 120000.00, 'INR', true
FROM categories c
WHERE c.name = 'IT & Hardware'
  AND NOT EXISTS (SELECT 1 FROM catalog_items WHERE name = 'Standard Ergonomic Laptop');

INSERT INTO catalog_items (category_id, name, description, estimated_price, currency, is_active)
SELECT c.id, 'Ergonomic Desk Chair', 'Adjustable lumbar mesh ergonomic chair', 15000.00, 'INR', true
FROM categories c
WHERE c.name = 'Office Supplies'
  AND NOT EXISTS (SELECT 1 FROM catalog_items WHERE name = 'Ergonomic Desk Chair');

-- 3. Ensure baseline inventory rows exist for seeded catalog items and default warehouse
INSERT INTO inventory (catalog_item_id, warehouse_id, available_qty, quarantine_qty, reorder_level)
SELECT ci.id, w.id, 50, 0, 10
FROM catalog_items ci, warehouses w
WHERE ci.name = 'Standard Ergonomic Laptop'
  AND w.code = 'WH-BLR-01'
  AND NOT EXISTS (SELECT 1 FROM inventory inv WHERE inv.catalog_item_id = ci.id);

INSERT INTO inventory (catalog_item_id, warehouse_id, available_qty, quarantine_qty, reorder_level)
SELECT ci.id, w.id, 20, 0, 5
FROM catalog_items ci, warehouses w
WHERE ci.name = 'Ergonomic Desk Chair'
  AND w.code = 'WH-BLR-01'
  AND NOT EXISTS (SELECT 1 FROM inventory inv WHERE inv.catalog_item_id = ci.id);
