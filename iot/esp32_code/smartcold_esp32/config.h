// Pins and timing. Change this file if your wiring is different.
#pragma once
#include <Arduino.h>

const char FIRMWARE_VERSION[] = "1.0.0";

// ---- Which parts are connected? Start with false for parts you do not have yet. ----
const bool HAS_HUMIDITY_SENSOR = true;   // DHT22
const bool HAS_DOOR_SENSOR = true;       // reed switch
const bool HAS_MAINS_SENSOR = false;     // two resistors on the 5 V adapter, see the guide
const bool HAS_GPS = false;              // NEO-6M

// ---- Pins ----
const int PIN_TEMPERATURE = 4;           // DS18B20 data, with 4.7 kOhm to 3.3 V
const int PIN_HUMIDITY = 27;             // DHT22 data
const int PIN_DOOR = 33;                 // reed switch to GND. Closed door = contact closed
const int PIN_RELAY = 26;                // relay input
const int PIN_BUZZER = 25;               // active buzzer
const int PIN_MAINS = 34;                // half of the adapter voltage
const int PIN_GPS_RX = 16;               // connect to TX of the GPS module
const int PIN_GPS_TX = 17;               // connect to RX of the GPS module
const int PIN_LED = 2;                   // blue light on the board
const int PIN_BUTTON = 0;                // BOOT button on the board

// Most blue relay modules switch ON when the input is LOW. If your fan runs when it should not, change this.
const bool RELAY_ACTIVE_LOW = true;

// ---- Timing ----
const uint32_t MEASURE_EVERY_MS = 2000;
const uint32_t SEND_EVERY_MS = 5000;     // use 10000 with a free cloud broker
const uint32_t MUTE_MS = 10 * 60 * 1000; // how long the button silences the buzzer

// After a sensor failure the cooling runs in a fixed cycle. For a short demonstration use 30 and 60.
const uint32_t SAFE_ON_SECONDS = 300;
const uint32_t SAFE_OFF_SECONDS = 600;
// Manual mode ends by itself, so nobody can forget it
const uint32_t MANUAL_SECONDS = 15 * 60;
