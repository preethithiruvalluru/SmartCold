-- Read-only checks. Run any time to see what is in the database.
USE smartcold;
SET time_zone = '+00:00';

SELECT 'A. Rows in each table' AS check_name;
SELECT 'users' AS table_name, COUNT(*) AS rows_found FROM users
UNION ALL SELECT 'products', COUNT(*) FROM products
UNION ALL SELECT 'storage_units', COUNT(*) FROM storage_units
UNION ALL SELECT 'devices', COUNT(*) FROM devices
UNION ALL SELECT 'sensors', COUNT(*) FROM sensors
UNION ALL SELECT 'shipments', COUNT(*) FROM shipments
UNION ALL SELECT 'user_assignments', COUNT(*) FROM user_assignments
UNION ALL SELECT 'temperature_readings', COUNT(*) FROM temperature_readings
UNION ALL SELECT 'humidity_readings', COUNT(*) FROM humidity_readings
UNION ALL SELECT 'gps_locations', COUNT(*) FROM gps_locations
UNION ALL SELECT 'cooling_logs', COUNT(*) FROM cooling_logs
UNION ALL SELECT 'alerts', COUNT(*) FROM alerts
UNION ALL SELECT 'device_status', COUNT(*) FROM device_status
UNION ALL SELECT 'spoilage_predictions', COUNT(*) FROM spoilage_predictions
UNION ALL SELECT 'chat_history', COUNT(*) FROM chat_history;

SELECT 'B. Latest temperature in each unit' AS check_name;
SELECT u.code, r.temperature_c AS temp_c, u.min_temp_c AS min_c, u.max_temp_c AS max_c,
  CASE
    WHEN r.temperature_c < u.min_temp_c OR r.temperature_c > u.max_temp_c THEN 'CRITICAL'
    WHEN r.temperature_c < u.min_temp_c + u.warning_margin_c
      OR r.temperature_c > u.max_temp_c - u.warning_margin_c THEN 'WARNING'
    ELSE 'NORMAL'
  END AS temp_status,
  IF(r.cooling_on, 'ON', 'OFF') AS cooling, r.source
FROM storage_units u
JOIN temperature_readings r ON r.id =
  (SELECT id FROM temperature_readings WHERE storage_unit_id = u.id ORDER BY recorded_at DESC LIMIT 1)
ORDER BY u.id;

SELECT 'C. Active shipments' AS check_name;
SELECT s.shipment_code, p.name AS product, u.code AS unit, s.status
FROM shipments s
JOIN products p ON p.id = s.product_id
JOIN storage_units u ON u.id = s.storage_unit_id
WHERE s.status IN ('IN_TRANSIT', 'IN_STORAGE')
ORDER BY s.shipment_code;

SELECT 'D. Open alerts' AS check_name;
SELECT a.severity, a.alert_type, u.code AS unit, s.shipment_code
FROM alerts a
JOIN storage_units u ON u.id = a.storage_unit_id
LEFT JOIN shipments s ON s.id = a.shipment_id
WHERE a.status = 'OPEN'
ORDER BY a.opened_at;
