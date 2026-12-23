-- SmartCold database structure (MySQL 8.0.16 or newer).
-- Safe to run again: it only creates what is missing and never deletes anything.
-- All date and time values are stored in UTC.

CREATE DATABASE IF NOT EXISTS smartcold CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE smartcold;
SET time_zone = '+00:00';

-- 1. People who log in
CREATE TABLE IF NOT EXISTS users (
  id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  full_name     VARCHAR(100) NOT NULL,
  email         VARCHAR(150) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role          VARCHAR(30)  NULL,                       -- empty until an Admin approves
  status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
  created_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_users_email UNIQUE (email),
  CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'WAREHOUSE_MANAGER', 'TRANSPORT_MANAGER')),
  CONSTRAINT ck_users_status CHECK (status IN ('PENDING', 'ACTIVE', 'DISABLED')),
  CONSTRAINT ck_users_active_has_role CHECK (status <> 'ACTIVE' OR role IS NOT NULL)
);

-- 2. Product types and the storage conditions allowed for each
CREATE TABLE IF NOT EXISTS products (
  id               BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name             VARCHAR(100) NOT NULL,
  category         VARCHAR(30)  NOT NULL,
  min_temp_c       DECIMAL(5,2) NOT NULL,
  max_temp_c       DECIMAL(5,2) NOT NULL,
  target_temp_c    DECIMAL(5,2) NOT NULL,
  warning_margin_c DECIMAL(4,2) NOT NULL DEFAULT 1.00,   -- orange zone near a limit
  min_humidity_pct DECIMAL(5,2) NULL,                    -- empty = humidity not checked
  max_humidity_pct DECIMAL(5,2) NULL,
  limit_source     VARCHAR(500) NOT NULL,                -- where the numbers came from
  active           BOOLEAN      NOT NULL DEFAULT TRUE,
  created_at       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_products_name UNIQUE (name),
  CONSTRAINT ck_products_category CHECK (category IN
    ('VACCINE_MEDICINE', 'DAIRY', 'FRUIT_VEGETABLE', 'FISH_MEAT', 'FROZEN')),
  CONSTRAINT ck_products_temp CHECK (min_temp_c < target_temp_c AND target_temp_c < max_temp_c),
  CONSTRAINT ck_products_margin CHECK (warning_margin_c >= 0 AND warning_margin_c * 2 < max_temp_c - min_temp_c),
  CONSTRAINT ck_products_humidity CHECK (min_humidity_pct < max_humidity_pct)
);

-- 3. Cold rooms, truck containers and boxes, with the settings currently in force
CREATE TABLE IF NOT EXISTS storage_units (
  id                       BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  code                     VARCHAR(30)  NOT NULL,
  name                     VARCHAR(100) NOT NULL,
  unit_type                VARCHAR(20)  NOT NULL,
  location_text            VARCHAR(200) NULL,
  min_temp_c               DECIMAL(5,2) NOT NULL,
  max_temp_c               DECIMAL(5,2) NOT NULL,
  target_temp_c            DECIMAL(5,2) NOT NULL,
  cool_on_temp_c           DECIMAL(5,2) NOT NULL,
  cool_off_temp_c          DECIMAL(5,2) NOT NULL,
  warning_margin_c         DECIMAL(4,2) NOT NULL DEFAULT 1.00,
  min_humidity_pct         DECIMAL(5,2) NULL,
  max_humidity_pct         DECIMAL(5,2) NULL,
  min_on_seconds           INT          NOT NULL DEFAULT 60,
  min_off_seconds          INT          NOT NULL DEFAULT 180,
  recovery_timeout_seconds INT          NOT NULL DEFAULT 600,
  door_open_alert_seconds  INT          NOT NULL DEFAULT 120,
  control_mode             VARCHAR(10)  NOT NULL DEFAULT 'AUTO',
  config_version           INT          NOT NULL DEFAULT 1,
  active                   BOOLEAN      NOT NULL DEFAULT TRUE,
  created_at               DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at               DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_units_code UNIQUE (code),
  CONSTRAINT ck_units_type CHECK (unit_type IN ('COLD_ROOM', 'VEHICLE', 'BOX')),
  CONSTRAINT ck_units_mode CHECK (control_mode IN ('AUTO', 'MANUAL')),
  -- Cooling must switch inside the allowed range, with a gap between ON and OFF (hysteresis)
  CONSTRAINT ck_units_control_band CHECK (
        min_temp_c < cool_off_temp_c
    AND cool_off_temp_c < cool_on_temp_c
    AND cool_on_temp_c < max_temp_c
    AND target_temp_c BETWEEN cool_off_temp_c AND cool_on_temp_c),
  CONSTRAINT ck_units_timers CHECK (min_on_seconds >= 0 AND min_off_seconds >= 0
    AND recovery_timeout_seconds > 0 AND door_open_alert_seconds > 0)
);

-- 4. ESP32 boards (or simulated ones). One per storage unit.
CREATE TABLE IF NOT EXISTS devices (
  id               BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  device_uid       VARCHAR(40) NOT NULL,
  storage_unit_id  BIGINT      NOT NULL,
  source_type      VARCHAR(10) NOT NULL,
  firmware_version VARCHAR(20) NULL,
  active           BOOLEAN     NOT NULL DEFAULT TRUE,
  created_at       DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at       DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_devices_uid UNIQUE (device_uid),
  CONSTRAINT uq_devices_unit UNIQUE (storage_unit_id),
  CONSTRAINT fk_devices_unit FOREIGN KEY (storage_unit_id) REFERENCES storage_units (id),
  CONSTRAINT ck_devices_source CHECK (source_type IN ('HARDWARE', 'SIMULATED'))
);

-- 5. Sensors attached to a device
CREATE TABLE IF NOT EXISTS sensors (
  id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  device_id   BIGINT      NOT NULL,
  sensor_type VARCHAR(20) NOT NULL,
  model       VARCHAR(40) NOT NULL,
  label       VARCHAR(40) NOT NULL DEFAULT 'main',
  status      VARCHAR(10) NOT NULL DEFAULT 'OK',
  created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_sensors UNIQUE (device_id, sensor_type, label),
  CONSTRAINT fk_sensors_device FOREIGN KEY (device_id) REFERENCES devices (id),
  CONSTRAINT ck_sensors_type CHECK (sensor_type IN ('TEMPERATURE', 'HUMIDITY', 'DOOR', 'GPS')),
  CONSTRAINT ck_sensors_status CHECK (status IN ('OK', 'FAULT', 'DISABLED'))
);

-- 6. Shipments (batches of a product held in a storage unit)
CREATE TABLE IF NOT EXISTS shipments (
  id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  shipment_code   VARCHAR(30)  NOT NULL,
  product_id      BIGINT       NOT NULL,
  storage_unit_id BIGINT       NOT NULL,
  quantity        INT          NULL,
  quantity_unit   VARCHAR(20)  NULL,
  origin          VARCHAR(120) NULL,
  destination     VARCHAR(120) NULL,
  destination_lat DECIMAL(9,6) NULL,
  destination_lng DECIMAL(9,6) NULL,
  status          VARCHAR(20)  NOT NULL DEFAULT 'PLANNED',
  started_at      DATETIME(3)  NULL,
  expected_end_at DATETIME(3)  NULL,
  ended_at        DATETIME(3)  NULL,
  -- Filled in by MySQL. Allows only one active shipment per storage unit.
  active_unit_id  BIGINT GENERATED ALWAYS AS
    (IF(status IN ('IN_TRANSIT', 'IN_STORAGE'), storage_unit_id, NULL)) VIRTUAL,
  created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_shipments_code UNIQUE (shipment_code),
  CONSTRAINT uq_shipments_active_unit UNIQUE (active_unit_id),
  CONSTRAINT fk_shipments_product FOREIGN KEY (product_id) REFERENCES products (id),
  CONSTRAINT fk_shipments_unit FOREIGN KEY (storage_unit_id) REFERENCES storage_units (id),
  CONSTRAINT ck_shipments_status CHECK (status IN
    ('PLANNED', 'IN_TRANSIT', 'IN_STORAGE', 'DELIVERED', 'CANCELLED')),
  CONSTRAINT ck_shipments_dates CHECK (ended_at >= started_at),
  INDEX idx_shipments_status (status)
);

-- 7. Which manager looks after which unit or shipment
CREATE TABLE IF NOT EXISTS user_assignments (
  id              BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id         BIGINT      NOT NULL,
  storage_unit_id BIGINT      NULL,
  shipment_id     BIGINT      NULL,
  created_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_assign_unit UNIQUE (user_id, storage_unit_id),
  CONSTRAINT uq_assign_shipment UNIQUE (user_id, shipment_id),
  CONSTRAINT fk_assign_user FOREIGN KEY (user_id) REFERENCES users (id),
  CONSTRAINT fk_assign_unit FOREIGN KEY (storage_unit_id) REFERENCES storage_units (id),
  CONSTRAINT fk_assign_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
  CONSTRAINT ck_assign_one_target CHECK ((storage_unit_id IS NULL) <> (shipment_id IS NULL))
);

-- 8. Temperature readings
CREATE TABLE IF NOT EXISTS temperature_readings (
  id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  message_id      VARCHAR(64)  NOT NULL,                 -- stops the same reading being saved twice
  sensor_id       BIGINT       NOT NULL,
  storage_unit_id BIGINT       NOT NULL,
  shipment_id     BIGINT       NULL,
  temperature_c   DECIMAL(5,2) NOT NULL,
  cooling_on      BOOLEAN      NOT NULL,
  door_open       BOOLEAN      NOT NULL DEFAULT FALSE,
  source          VARCHAR(10)  NOT NULL,
  recorded_at     DATETIME(3)  NOT NULL,                 -- when the device measured it
  received_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_temp_message UNIQUE (sensor_id, message_id),
  CONSTRAINT fk_temp_sensor FOREIGN KEY (sensor_id) REFERENCES sensors (id),
  CONSTRAINT fk_temp_unit FOREIGN KEY (storage_unit_id) REFERENCES storage_units (id),
  CONSTRAINT fk_temp_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
  CONSTRAINT ck_temp_source CHECK (source IN ('HARDWARE', 'SIMULATED', 'SAMPLE')),
  -- Rejects the DS18B20 error values -127 and 85
  CONSTRAINT ck_temp_range CHECK (temperature_c >= -55 AND temperature_c < 85),
  INDEX idx_temp_unit_time (storage_unit_id, recorded_at),
  INDEX idx_temp_shipment_time (shipment_id, recorded_at)
);

-- 9. Humidity readings
CREATE TABLE IF NOT EXISTS humidity_readings (
  id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  message_id      VARCHAR(64)  NOT NULL,
  sensor_id       BIGINT       NOT NULL,
  storage_unit_id BIGINT       NOT NULL,
  shipment_id     BIGINT       NULL,
  humidity_pct    DECIMAL(5,2) NOT NULL,
  source          VARCHAR(10)  NOT NULL,
  recorded_at     DATETIME(3)  NOT NULL,
  received_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_hum_message UNIQUE (sensor_id, message_id),
  CONSTRAINT fk_hum_sensor FOREIGN KEY (sensor_id) REFERENCES sensors (id),
  CONSTRAINT fk_hum_unit FOREIGN KEY (storage_unit_id) REFERENCES storage_units (id),
  CONSTRAINT fk_hum_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
  CONSTRAINT ck_hum_source CHECK (source IN ('HARDWARE', 'SIMULATED', 'SAMPLE')),
  CONSTRAINT ck_hum_range CHECK (humidity_pct BETWEEN 0 AND 100),
  INDEX idx_hum_unit_time (storage_unit_id, recorded_at),
  INDEX idx_hum_shipment_time (shipment_id, recorded_at)
);

-- 10. GPS positions
CREATE TABLE IF NOT EXISTS gps_locations (
  id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  message_id      VARCHAR(64)  NOT NULL,
  sensor_id       BIGINT       NOT NULL,
  storage_unit_id BIGINT       NOT NULL,
  shipment_id     BIGINT       NULL,
  latitude        DECIMAL(9,6) NOT NULL,
  longitude       DECIMAL(9,6) NOT NULL,
  speed_kmph      DECIMAL(5,1) NULL,
  source          VARCHAR(10)  NOT NULL,
  recorded_at     DATETIME(3)  NOT NULL,
  received_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_gps_message UNIQUE (sensor_id, message_id),
  CONSTRAINT fk_gps_sensor FOREIGN KEY (sensor_id) REFERENCES sensors (id),
  CONSTRAINT fk_gps_unit FOREIGN KEY (storage_unit_id) REFERENCES storage_units (id),
  CONSTRAINT fk_gps_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
  CONSTRAINT ck_gps_source CHECK (source IN ('HARDWARE', 'SIMULATED', 'SAMPLE')),
  CONSTRAINT ck_gps_range CHECK (latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180),
  INDEX idx_gps_shipment_time (shipment_id, recorded_at)
);

-- 11. Every cooling ON / OFF event
CREATE TABLE IF NOT EXISTS cooling_logs (
  id                   BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  message_id           VARCHAR(64)  NOT NULL,
  device_id            BIGINT       NOT NULL,
  storage_unit_id      BIGINT       NOT NULL,
  shipment_id          BIGINT       NULL,
  action               VARCHAR(3)   NOT NULL,
  control_mode         VARCHAR(10)  NOT NULL,
  reason               VARCHAR(40)  NOT NULL,
  temperature_c        DECIMAL(5,2) NULL,
  requested_by_user_id BIGINT       NULL,                -- only for manual actions
  source               VARCHAR(10)  NOT NULL,
  occurred_at          DATETIME(3)  NOT NULL,
  received_at          DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_cool_message UNIQUE (device_id, message_id),
  CONSTRAINT fk_cool_device FOREIGN KEY (device_id) REFERENCES devices (id),
  CONSTRAINT fk_cool_unit FOREIGN KEY (storage_unit_id) REFERENCES storage_units (id),
  CONSTRAINT fk_cool_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
  CONSTRAINT fk_cool_user FOREIGN KEY (requested_by_user_id) REFERENCES users (id),
  CONSTRAINT ck_cool_action CHECK (action IN ('ON', 'OFF')),
  CONSTRAINT ck_cool_mode CHECK (control_mode IN ('AUTO', 'MANUAL', 'SAFE')),
  CONSTRAINT ck_cool_source CHECK (source IN ('HARDWARE', 'SIMULATED', 'SAMPLE')),
  INDEX idx_cool_unit_time (storage_unit_id, occurred_at)
);

-- 12. Alerts
CREATE TABLE IF NOT EXISTS alerts (
  id                  BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  alert_type          VARCHAR(30)  NOT NULL,
  severity            VARCHAR(10)  NOT NULL,
  status              VARCHAR(10)  NOT NULL DEFAULT 'OPEN',
  storage_unit_id     BIGINT       NOT NULL,
  shipment_id         BIGINT       NULL,
  description         VARCHAR(500) NOT NULL,
  recommended_action  VARCHAR(500) NOT NULL,
  trigger_value       DECIMAL(7,2) NULL,
  limit_value         DECIMAL(7,2) NULL,
  opened_at           DATETIME(3)  NOT NULL,
  last_seen_at        DATETIME(3)  NOT NULL,
  resolved_at         DATETIME(3)  NULL,
  resolved_by_user_id BIGINT       NULL,                 -- empty = cleared automatically
  email_sent_at       DATETIME(3)  NULL,
  -- Filled in by MySQL. Allows only one OPEN alert per problem.
  open_key            VARCHAR(80) GENERATED ALWAYS AS
    (IF(status = 'OPEN', CONCAT_WS(':', alert_type, storage_unit_id, IFNULL(shipment_id, 0)), NULL)) VIRTUAL,
  CONSTRAINT uq_alerts_open UNIQUE (open_key),
  CONSTRAINT fk_alerts_unit FOREIGN KEY (storage_unit_id) REFERENCES storage_units (id),
  CONSTRAINT fk_alerts_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
  CONSTRAINT fk_alerts_user FOREIGN KEY (resolved_by_user_id) REFERENCES users (id),
  CONSTRAINT ck_alerts_type CHECK (alert_type IN
    ('HIGH_TEMPERATURE', 'LOW_TEMPERATURE', 'ABNORMAL_HUMIDITY', 'DOOR_OPEN', 'POWER_FAILURE',
     'COOLING_FAILURE', 'SENSOR_FAILURE', 'DEVICE_OFFLINE', 'SHIPMENT_VIOLATION',
     'HIGH_SPOILAGE_RISK', 'MAINTENANCE')),
  CONSTRAINT ck_alerts_severity CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
  CONSTRAINT ck_alerts_status CHECK (status IN ('OPEN', 'RESOLVED')),
  CONSTRAINT ck_alerts_resolved CHECK ((status = 'RESOLVED') = (resolved_at IS NOT NULL)),
  INDEX idx_alerts_status (status, severity, opened_at),
  INDEX idx_alerts_unit_time (storage_unit_id, opened_at),
  INDEX idx_alerts_shipment_time (shipment_id, opened_at)
);

-- 13. Latest known state of each device
CREATE TABLE IF NOT EXISTS device_status (
  id                     BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  device_id              BIGINT      NOT NULL,
  connectivity           VARCHAR(10) NOT NULL DEFAULT 'OFFLINE',
  last_seen_at           DATETIME(3) NULL,
  mains_power            BOOLEAN     NULL,
  sensor_ok              BOOLEAN     NULL,
  door_open              BOOLEAN     NULL,
  cooling_on             BOOLEAN     NULL,
  control_mode           VARCHAR(10) NULL,
  applied_config_version INT         NULL,               -- compare with storage_units.config_version
  updated_at             DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  CONSTRAINT uq_status_device UNIQUE (device_id),
  CONSTRAINT fk_status_device FOREIGN KEY (device_id) REFERENCES devices (id),
  CONSTRAINT ck_status_connectivity CHECK (connectivity IN ('ONLINE', 'OFFLINE')),
  CONSTRAINT ck_status_mode CHECK (control_mode IN ('AUTO', 'MANUAL', 'SAFE'))
);

-- 14. Machine learning results
CREATE TABLE IF NOT EXISTS spoilage_predictions (
  id             BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
  shipment_id    BIGINT        NOT NULL,
  risk_level     VARCHAR(10)   NOT NULL,
  risk_score     DECIMAL(5,4)  NOT NULL,                 -- 0 to 1
  explanation    VARCHAR(1000) NOT NULL,
  input_features JSON          NULL,                     -- what the model was given
  model_version  VARCHAR(50)   NOT NULL,
  is_demo        BOOLEAN       NOT NULL DEFAULT TRUE,
  predicted_at   DATETIME(3)   NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_pred_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id),
  CONSTRAINT ck_pred_level CHECK (risk_level IN ('LOW', 'MEDIUM', 'HIGH')),
  CONSTRAINT ck_pred_score CHECK (risk_score BETWEEN 0 AND 1),
  INDEX idx_pred_shipment_time (shipment_id, predicted_at)
);

-- 15. Chatbot messages
CREATE TABLE IF NOT EXISTS chat_history (
  id              BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id         BIGINT      NOT NULL,
  conversation_id CHAR(36)    NOT NULL,
  sender          VARCHAR(10) NOT NULL,
  mode            VARCHAR(12) NOT NULL,
  message         TEXT        NOT NULL,
  created_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  cleared_at      DATETIME(3) NULL,                      -- set by "Clear conversation"
  CONSTRAINT fk_chat_user FOREIGN KEY (user_id) REFERENCES users (id),
  CONSTRAINT ck_chat_sender CHECK (sender IN ('USER', 'ASSISTANT')),
  CONSTRAINT ck_chat_mode CHECK (mode IN ('GENERAL', 'MONITORING', 'EMERGENCY')),
  INDEX idx_chat_user_conversation (user_id, conversation_id, created_at)
);
