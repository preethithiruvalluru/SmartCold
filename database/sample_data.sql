-- SmartCold SAMPLE data. Everything here is made up for testing; readings are tagged SAMPLE.
-- Temperature limits are demonstration settings. Always confirm the real requirement
-- on the product label or with the supplier.

USE smartcold;
SET time_zone = '+00:00';

-- Stop if there is already data, so nothing is ever duplicated or overwritten
DROP PROCEDURE IF EXISTS sc_assert_empty;
DELIMITER $$
CREATE PROCEDURE sc_assert_empty()
BEGIN
  IF EXISTS (SELECT 1 FROM users) OR EXISTS (SELECT 1 FROM products) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'The database already has data. Nothing was changed.';
  END IF;
END$$
DELIMITER ;
CALL sc_assert_empty();
DROP PROCEDURE sc_assert_empty;

-- "Now", rounded down to the minute. Readings cover the 6 hours before it.
-- (TiDB does not accept a bracket directly after INTERVAL, so the 5 comes first below.)
SET @now = CAST(DATE_FORMAT(UTC_TIMESTAMP(), '%Y-%m-%d %H:%i:00') AS DATETIME(3));

START TRANSACTION;

-- Sample users cannot log in yet. Phase 3 sets their passwords.
INSERT INTO users (id, full_name, email, password_hash, role, status) VALUES
  (1, 'Demo Admin',             'admin@smartcold.example',     'NOT_SET', 'ADMIN',             'ACTIVE'),
  (2, 'Demo Warehouse Manager', 'warehouse@smartcold.example', 'NOT_SET', 'WAREHOUSE_MANAGER', 'ACTIVE'),
  (3, 'Demo Transport Manager', 'transport@smartcold.example', 'NOT_SET', 'TRANSPORT_MANAGER', 'ACTIVE'),
  (4, 'Demo New User',          'newuser@smartcold.example',   'NOT_SET', NULL,                'PENDING');

INSERT INTO products (id, name, category, min_temp_c, max_temp_c, target_temp_c, warning_margin_c,
                      min_humidity_pct, max_humidity_pct, limit_source) VALUES
  (1, 'Refrigerated vaccine', 'VACCINE_MEDICINE', 2, 8, 5, 1, NULL, NULL,
      'CDC vaccine storage guidance: 2 to 8 C for refrigerated vaccines'),
  (2, 'Pasteurised milk', 'DAIRY', 0, 4, 2, 1, NULL, NULL,
      'Demo value. 4 C maximum follows an FSSAI processing checklist; rules differ by country. Minimum is a demo choice'),
  (3, 'Bananas (unripe)', 'FRUIT_VEGETABLE', 13, 14, 13.5, 0.2, 90, 95,
      'UC Davis Postharvest: 13 to 14 C and 90 to 95 percent relative humidity'),
  (4, 'Fresh fish (chilled)', 'FISH_MEAT', -1, 2, 0, 0.5, NULL, NULL,
      'Demo range around melting ice, as described in Codex CXC 52-2003'),
  (5, 'Quick-frozen food', 'FROZEN', -30, -18, -22, 1, NULL, NULL,
      'Codex CXC 8-1976: -18 C or colder. Minimum is a demo choice');

-- BOX-01 is kept empty for your real ESP32 hardware
INSERT INTO storage_units (id, code, name, unit_type, location_text,
    min_temp_c, max_temp_c, target_temp_c, cool_on_temp_c, cool_off_temp_c, warning_margin_c,
    min_humidity_pct, max_humidity_pct, min_on_seconds, min_off_seconds) VALUES
  (1, 'CR-VAC-01', 'Vaccine cold room',    'COLD_ROOM', 'Sample warehouse, room 1',   2,   8,    5,  6.5,  4.5, 1,   NULL, NULL, 60, 180),
  (2, 'TRK-01',    'Refrigerated truck 1', 'VEHICLE',   'On the road',                0,   4,    2,    3,  1.5, 1,   NULL, NULL, 60, 180),
  (3, 'RIPE-01',   'Banana store',         'COLD_ROOM', 'Sample warehouse, room 2',  13,  14, 13.5, 13.8, 13.2, 0.2, 90,   95,   60, 180),
  (4, 'FRZ-01',    'Frozen food store',    'COLD_ROOM', 'Sample warehouse, room 3', -30, -18,  -22,  -20,  -23, 1,   NULL, NULL, 60, 180),
  (5, 'BOX-01',    'Demo box (hardware)',  'BOX',       'Your project table',         2,   8,    5,  6.5,  4.5, 1,   NULL, NULL, 30, 30);

INSERT INTO devices (id, device_uid, storage_unit_id, source_type) VALUES
  (1, 'SIM-001', 1, 'SIMULATED'),
  (2, 'SIM-002', 2, 'SIMULATED'),
  (3, 'SIM-003', 3, 'SIMULATED'),
  (4, 'SIM-004', 4, 'SIMULATED'),
  (5, 'ESP32-001', 5, 'HARDWARE');

INSERT INTO sensors (device_id, sensor_type, model)
SELECT d.id, t.sensor_type, t.model
FROM devices d
CROSS JOIN (SELECT 'TEMPERATURE' AS sensor_type, 'DS18B20' AS model
            UNION ALL SELECT 'HUMIDITY', 'DHT22'
            UNION ALL SELECT 'DOOR', 'Reed switch') t;
INSERT INTO sensors (device_id, sensor_type, model) VALUES (2, 'GPS', 'NEO-6M');

-- The route (Hyderabad to Vijayawada) is only an example
INSERT INTO shipments (id, shipment_code, product_id, storage_unit_id, quantity, quantity_unit,
    origin, destination, destination_lat, destination_lng, status, started_at, ended_at) VALUES
  (1, 'SHP-1001', 1, 1, 500,  'vials',  'Sample supplier', 'Sample warehouse', NULL, NULL,
      'IN_STORAGE', @now - INTERVAL 2 DAY, NULL),
  (2, 'SHP-1002', 2, 2, 1200, 'litres', 'Hyderabad', 'Vijayawada', 16.506174, 80.648015,
      'IN_TRANSIT', @now - INTERVAL 6 HOUR, NULL),
  (3, 'SHP-1003', 3, 3, 800,  'kg',     'Sample farm', 'Sample warehouse', NULL, NULL,
      'IN_STORAGE', @now - INTERVAL 1 DAY, NULL),
  (4, 'SHP-1004', 5, 4, 350,  'cartons', 'Sample factory', 'Sample warehouse', NULL, NULL,
      'IN_STORAGE', @now - INTERVAL 5 DAY, NULL),
  (5, 'SHP-0999', 4, 2, 300,  'kg',     'Sample harbour', 'Sample market', NULL, NULL,
      'DELIVERED', @now - INTERVAL 3 DAY, @now - INTERVAL 2 DAY);

INSERT INTO user_assignments (user_id, storage_unit_id, shipment_id) VALUES
  (2, 1, NULL), (2, 3, NULL), (2, 4, NULL),
  (3, 2, NULL), (3, NULL, 2);

-- Temperature: one reading every 5 minutes (n = 0 to 72) for units 1 to 4.
-- Cooling goes ON at the upper switching point and OFF at the lower one.
-- From n = 63 the truck door is opened and its temperature goes above the limit.
INSERT INTO temperature_readings (message_id, sensor_id, storage_unit_id, shipment_id,
    temperature_c, cooling_on, door_open, source, recorded_at)
WITH RECURSIVE seq (n) AS (SELECT 0 UNION ALL SELECT n + 1 FROM seq WHERE n < 72)
SELECT CONCAT(d.device_uid, '-', LPAD(seq.n, 4, '0')), s.id, u.id, sh.id,
  ROUND(CASE
    WHEN u.code = 'TRK-01' AND seq.n >= 63
      THEN ELT(seq.n - 62, 3.4, 4.6, 5.8, 6.2, 5.9, 5.6, 5.3, 5.0, 4.7, 4.5)
    WHEN MOD(seq.n, 8) <= 5
      THEN u.cool_off_temp_c + (u.cool_on_temp_c - u.cool_off_temp_c) * MOD(seq.n, 8) / 5
    ELSE u.cool_on_temp_c - (u.cool_on_temp_c - u.cool_off_temp_c) * (MOD(seq.n, 8) - 5) / 3
  END, 2),
  (u.code = 'TRK-01' AND seq.n >= 63) OR MOD(seq.n, 8) >= 5,
  (u.code = 'TRK-01' AND seq.n BETWEEN 63 AND 65),
  'SAMPLE',
  @now - INTERVAL 5 * (72 - seq.n) MINUTE
FROM seq
JOIN storage_units u ON u.code <> 'BOX-01'
JOIN devices d ON d.storage_unit_id = u.id
JOIN sensors s ON s.device_id = d.id AND s.sensor_type = 'TEMPERATURE'
LEFT JOIN shipments sh ON sh.storage_unit_id = u.id AND sh.status IN ('IN_STORAGE', 'IN_TRANSIT');

-- Humidity. From n = 66 the banana store becomes too dry.
INSERT INTO humidity_readings (message_id, sensor_id, storage_unit_id, shipment_id,
    humidity_pct, source, recorded_at)
WITH RECURSIVE seq (n) AS (SELECT 0 UNION ALL SELECT n + 1 FROM seq WHERE n < 72)
SELECT CONCAT(d.device_uid, '-', LPAD(seq.n, 4, '0')), s.id, u.id, sh.id,
  CASE
    WHEN u.code = 'RIPE-01' AND seq.n >= 66 THEN 84 + MOD(seq.n, 3) * 0.5
    ELSE ELT(u.id, 45, 70, 92, 55) + MOD(seq.n, 5) * 0.4
  END,
  'SAMPLE',
  @now - INTERVAL 5 * (72 - seq.n) MINUTE
FROM seq
JOIN storage_units u ON u.code <> 'BOX-01'
JOIN devices d ON d.storage_unit_id = u.id
JOIN sensors s ON s.device_id = d.id AND s.sensor_type = 'HUMIDITY'
LEFT JOIN shipments sh ON sh.storage_unit_id = u.id AND sh.status IN ('IN_STORAGE', 'IN_TRANSIT');

-- Truck positions: 70 percent of the way along a straight line
INSERT INTO gps_locations (message_id, sensor_id, storage_unit_id, shipment_id,
    latitude, longitude, speed_kmph, source, recorded_at)
WITH RECURSIVE seq (n) AS (SELECT 0 UNION ALL SELECT n + 1 FROM seq WHERE n < 72)
SELECT CONCAT('SIM-002-', LPAD(seq.n, 4, '0')), s.id, 2, 2,
  ROUND(17.385044 + (16.506174 - 17.385044) * 0.7 * seq.n / 72, 6),
  ROUND(78.486671 + (80.648015 - 78.486671) * 0.7 * seq.n / 72, 6),
  30 + MOD(seq.n, 4) * 3,
  'SAMPLE',
  @now - INTERVAL 5 * (72 - seq.n) MINUTE
FROM seq
JOIN sensors s ON s.device_id = 2 AND s.sensor_type = 'GPS';

-- Cooling log: one row each time cooling changed in the temperature readings
INSERT INTO cooling_logs (message_id, device_id, storage_unit_id, shipment_id, action,
    control_mode, reason, temperature_c, source, occurred_at)
SELECT CONCAT(r.message_id, '-C'), d.id, r.storage_unit_id, r.shipment_id,
  IF(r.cooling_on, 'ON', 'OFF'), 'AUTO',
  IF(r.cooling_on, 'ABOVE_ON_THRESHOLD', 'BELOW_OFF_THRESHOLD'),
  r.temperature_c, 'SAMPLE', r.recorded_at
FROM (SELECT t.*, LAG(cooling_on) OVER (PARTITION BY storage_unit_id ORDER BY recorded_at) AS previous
      FROM temperature_readings t) r
JOIN devices d ON d.storage_unit_id = r.storage_unit_id
WHERE r.cooling_on <> r.previous;

INSERT INTO alerts (alert_type, severity, status, storage_unit_id, shipment_id, description,
    recommended_action, trigger_value, limit_value, opened_at, last_seen_at, resolved_at) VALUES
  ('HIGH_TEMPERATURE', 'CRITICAL', 'OPEN', 2, 2,
   'Truck temperature is above the 4 C limit.',
   'Check that the door is closed and cooling is running. Inspect the load.',
   6.2, 4, @now - INTERVAL 40 MINUTE, @now, NULL),
  ('DOOR_OPEN', 'WARNING', 'RESOLVED', 2, 2,
   'Truck door was left open.',
   'Close the door and check the temperature.',
   NULL, NULL, @now - INTERVAL 45 MINUTE, @now - INTERVAL 35 MINUTE, @now - INTERVAL 30 MINUTE),
  ('ABNORMAL_HUMIDITY', 'WARNING', 'OPEN', 3, 3,
   'Banana store humidity is below 90 percent.',
   'Check the humidifier and door seals.',
   84, 90, @now - INTERVAL 30 MINUTE, @now, NULL);

INSERT INTO device_status (device_id, connectivity, last_seen_at, mains_power, sensor_ok,
    door_open, cooling_on, control_mode, applied_config_version)
SELECT d.id, 'ONLINE', @now, TRUE, TRUE, r.door_open, r.cooling_on, 'AUTO', 1
FROM devices d
JOIN temperature_readings r ON r.storage_unit_id = d.storage_unit_id AND r.recorded_at = @now;
INSERT INTO device_status (device_id, connectivity) VALUES (5, 'OFFLINE');

-- Placeholder rows so later pages have something to show. No model produced these.
INSERT INTO spoilage_predictions (shipment_id, risk_level, risk_score, explanation, model_version, predicted_at) VALUES
  (1, 'LOW',    0.08, 'SAMPLE ROW, not from a model: temperature stayed in range.', 'SAMPLE', @now),
  (2, 'MEDIUM', 0.55, 'SAMPLE ROW, not from a model: about 40 minutes above the limit.', 'SAMPLE', @now);

INSERT INTO chat_history (user_id, conversation_id, sender, mode, message) VALUES
  (2, '00000000-0000-0000-0000-000000000001', 'USER', 'MONITORING', 'What is the current temperature?'),
  (2, '00000000-0000-0000-0000-000000000001', 'ASSISTANT', 'MONITORING', '(Sample row, not an answer of the AI.)');

COMMIT;
