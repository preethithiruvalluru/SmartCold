-- Account for the application. It can read and change data but cannot create or delete tables.
-- MySQL invents a strong password and shows it once.
CREATE USER IF NOT EXISTS 'smartcold_app'@'localhost' IDENTIFIED BY RANDOM PASSWORD;
GRANT SELECT, INSERT, UPDATE, DELETE ON smartcold.* TO 'smartcold_app'@'localhost';
