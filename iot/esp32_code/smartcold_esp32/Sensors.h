// Reads the sensors. Reading never makes the program wait for long.
#pragma once
#include <DHT.h>
#include <DallasTemperature.h>
#include <OneWire.h>
#include <TinyGPSPlus.h>

#include "config.h"

class Sensors {
 public:
  void begin() {
    ds18b20.begin();
    ds18b20.setWaitForConversion(false);  // the sensor needs 0.75 s. We do other things in that time
    ds18b20.requestTemperatures();
    lastMeasure = millis();
    if (HAS_HUMIDITY_SENSOR) dht.begin();
    if (HAS_DOOR_SENSOR) pinMode(PIN_DOOR, INPUT_PULLUP);
    if (HAS_GPS) Serial2.begin(9600, SERIAL_8N1, PIN_GPS_RX, PIN_GPS_TX);
  }

  // Returns true when there is a new temperature (or NAN for "sensor gave no value")
  bool newTemperature(float &celsius) {
    if (HAS_GPS) {
      while (Serial2.available()) gps.encode(Serial2.read());
    }
    if (millis() - lastMeasure < MEASURE_EVERY_MS) return false;
    lastMeasure = millis();
    celsius = ds18b20.getTempCByIndex(0);  // result of the measurement started last time
    // -127 = not connected, 85 = not measured yet
    if (celsius <= DEVICE_DISCONNECTED_C || celsius >= 85) {
      celsius = NAN;
      ds18b20.begin();  // finds the sensor again after a loose wire
      ds18b20.setWaitForConversion(false);
    }
    ds18b20.requestTemperatures();
    readHumidity();
    return true;
  }

  // NAN when the last 30 seconds gave no value
  float humidity() const { return millis() - humidityTime < 30000 ? lastHumidity : NAN; }

  bool doorOpen() const { return HAS_DOOR_SENSOR && digitalRead(PIN_DOOR) == HIGH; }

  // Two equal resistors halve the 5 V of the adapter to 2.5 V
  bool mainsPower() const { return !HAS_MAINS_SENSOR || analogReadMilliVolts(PIN_MAINS) > 1500; }

  bool hasPosition() { return HAS_GPS && gps.location.isValid() && gps.location.age() < 30000; }
  TinyGPSPlus gps;

 private:
  void readHumidity() {
    if (!HAS_HUMIDITY_SENSOR) return;
    float value = dht.readHumidity();
    if (!isnan(value) && value >= 0 && value <= 100) {
      lastHumidity = value;
      humidityTime = millis();
    }
  }

  OneWire wire{PIN_TEMPERATURE};
  DallasTemperature ds18b20{&wire};
  DHT dht{PIN_HUMIDITY, DHT22};
  uint32_t lastMeasure = 0;
  uint32_t humidityTime = 0;
  float lastHumidity = NAN;
};
