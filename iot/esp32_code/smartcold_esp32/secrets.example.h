// Private settings of ONE board. setup_iot.cmd copies this file to secrets.h and fills in the MQTT part.
// Type your Wi-Fi details in secrets.h, not here. Never publish secrets.h.
#pragma once

// The ESP32 supports only 2.4 GHz Wi-Fi
#define WIFI_NAME      "your-wifi-name"
#define WIFI_PASSWORD  "your-wifi-password"

// The same ID as on the website, page Devices
#define DEVICE_ID      "ESP32-001"

// The laptop that runs run_broker_lan.cmd. Find its address with the command: ipconfig
#define MQTT_HOST      "192.168.1.10"
#define MQTT_PORT      1884
#define MQTT_USER      DEVICE_ID
#define MQTT_PASSWORD  "created-by-setup_iot"

// true for a cloud broker (port 8883), false for the broker on your laptop
#define MQTT_USE_TLS   false
