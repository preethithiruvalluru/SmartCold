-- Tries to save bad data. Every test SHOULD end in an ERROR: that means the database
-- is protecting itself. Everything is rolled back, so your data does not change.
-- Run with "mysql --force" so it continues after each expected error.
USE smartcold;
START TRANSACTION;

SELECT 'Test 1: broken sensor value -127 (expect ERROR)' AS test;
INSERT INTO temperature_readings (message_id, sensor_id, storage_unit_id, temperature_c, cooling_on, source, recorded_at)
SELECT 'TEST-1', sensor_id, storage_unit_id, -127, FALSE, 'SAMPLE', UTC_TIMESTAMP(3) FROM temperature_readings LIMIT 1;

SELECT 'Test 2: same reading saved twice (expect ERROR)' AS test;
INSERT INTO temperature_readings (message_id, sensor_id, storage_unit_id, temperature_c, cooling_on, source, recorded_at)
SELECT message_id, sensor_id, storage_unit_id, temperature_c, cooling_on, source, recorded_at
FROM temperature_readings LIMIT 1;

SELECT 'Test 3: second active shipment in one unit (expect ERROR)' AS test;
INSERT INTO shipments (shipment_code, product_id, storage_unit_id, status) VALUES ('TEST-3', 1, 1, 'IN_STORAGE');

SELECT 'Test 4: second open alert for the same problem (expect ERROR)' AS test;
INSERT INTO alerts (alert_type, severity, storage_unit_id, shipment_id, description, recommended_action, opened_at, last_seen_at)
VALUES ('HIGH_TEMPERATURE', 'CRITICAL', 2, 2, 'test', 'test', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));

SELECT 'Test 5: cooling switch-on point above the maximum limit (expect ERROR)' AS test;
UPDATE storage_units SET cool_on_temp_c = 9 WHERE code = 'CR-VAC-01';

SELECT 'Test 6: shipment of a product that does not exist (expect ERROR)' AS test;
INSERT INTO shipments (shipment_code, product_id, storage_unit_id) VALUES ('TEST-6', 999, 1);

SELECT 'Test 7: active user without a role (expect ERROR)' AS test;
UPDATE users SET status = 'ACTIVE' WHERE email = 'newuser@smartcold.example';

ROLLBACK;
SELECT 'Finished. All changes were rolled back.' AS test;
