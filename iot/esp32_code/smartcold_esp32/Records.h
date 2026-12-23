// What the board tells the server: readings, cooling switches and answers.
#pragma once
#include <Arduino.h>
#include <ArduinoJson.h>
#include <time.h>

#include "CoolingController.h"
#include "secrets.h"

enum class Kind : uint8_t { READING, COOLING, COMMAND_ANSWER, SETTINGS_APPLIED };

const uint8_t RECORD_FORMAT = 1;  // change this number when you change the struct

// Fixed size, so it can be kept in a queue and in a file
struct Record {
  uint8_t format = RECORD_FORMAT;
  Kind kind = Kind::READING;
  Mode mode = Mode::AUTO;
  Reason reason = Reason::NONE;
  Answer answer = Answer::ACCEPTED;
  bool coolingOn = false;
  bool doorOpen = false;
  bool mainsPower = true;
  bool sensorOk = true;
  bool hasPosition = false;
  uint32_t bootId = 0;     // random for every start, so message IDs are never used twice
  uint32_t number = 0;
  uint32_t time = 0;       // seconds since 1970 (UTC), 0 = the clock is not set yet
  uint32_t uptime = 0;     // seconds since the start of the board
  uint32_t configVersion = 0;
  uint32_t waitSeconds = 0;
  float temperatureC = NAN;
  float humidityPct = NAN;
  float speedKmph = 0;
  double latitude = 0;
  double longitude = 0;
  char requestId[20] = "";

  bool worthStoring() const { return kind == Kind::READING || kind == Kind::COOLING; }
};

inline bool clockIsSet() { return time(nullptr) > 1700000000; }
inline uint32_t uptimeSeconds() { return (uint32_t)(esp_timer_get_time() / 1000000); }

inline const char *text(Mode m) {
  static const char *names[] = {"AUTO", "MANUAL", "SAFE"};
  return names[(int)m];
}
inline const char *text(Reason r) {
  static const char *names[] = {"NONE", "ABOVE_ON_THRESHOLD", "BELOW_OFF_THRESHOLD", "TOO_COLD", "MANUAL", "SENSOR_FAILURE_CYCLE"};
  return names[(int)r];
}
inline const char *text(Answer a) {
  static const char *names[] = {"ACCEPTED", "NOT_IN_MANUAL_MODE", "SENSOR_FAILED", "TOO_COLD", "MIN_OFF_TIME", "EXPIRED"};
  return names[(int)a];
}

// The part of the topic after smartcold/{device}/
inline const char *topicOf(const Record &r) {
  if (r.kind == Kind::READING) return "telemetry";
  return r.kind == Kind::SETTINGS_APPLIED ? "config/ack" : "event";
}

inline void addNumber(JsonDocument &doc, const char *name, float value, int digits) {
  if (isnan(value)) {
    doc[name] = nullptr;
  } else {
    doc[name] = serialized(String(value, digits));
  }
}

inline String toJson(const Record &r) {
  JsonDocument doc;
  if (r.kind == Kind::SETTINGS_APPLIED) {
    doc["configVersion"] = r.configVersion;
    doc["applied"] = true;
  } else if (r.kind == Kind::COMMAND_ANSWER) {
    doc["type"] = "COMMAND_RESULT";
    doc["requestId"] = r.requestId;
    doc["accepted"] = r.answer == Answer::ACCEPTED;
    doc["reason"] = text(r.answer);
    doc["waitSeconds"] = r.waitSeconds;
  } else {
    char id[80];
    snprintf(id, sizeof id, "%s-%08lx-%lu", DEVICE_ID, (unsigned long)r.bootId, (unsigned long)r.number);
    doc["messageId"] = id;
    doc["deviceId"] = DEVICE_ID;
    doc["source"] = "HARDWARE";
    if (r.time > 0) {
      time_t seconds = r.time;
      struct tm utc;
      gmtime_r(&seconds, &utc);
      char when[24];
      strftime(when, sizeof when, "%Y-%m-%dT%H:%M:%SZ", &utc);
      doc["recordedAt"] = when;
    } else {
      doc["ageSeconds"] = uptimeSeconds() - r.uptime;  // the server works out the time
    }
    doc["mode"] = text(r.mode);
    addNumber(doc, "temperatureC", r.temperatureC, 2);
    if (r.kind == Kind::COOLING) {
      doc["type"] = "COOLING";
      doc["action"] = r.coolingOn ? "ON" : "OFF";
      doc["reason"] = text(r.reason);
      if (r.requestId[0]) doc["requestId"] = r.requestId;
    } else {
      addNumber(doc, "humidityPct", r.humidityPct, 1);
      doc["doorOpen"] = r.doorOpen;
      doc["coolingOn"] = r.coolingOn;
      doc["mainsPower"] = r.mainsPower;
      doc["sensorOk"] = r.sensorOk;
      doc["configVersion"] = r.configVersion;
      if (r.hasPosition) {
        doc["gps"]["latitude"] = serialized(String(r.latitude, 6));
        doc["gps"]["longitude"] = serialized(String(r.longitude, 6));
        addNumber(doc, "speed", r.speedKmph, 1);
        doc["gps"]["speedKmph"] = doc["speed"];
        doc.remove("speed");
      }
    }
  }
  String json;
  serializeJson(doc, json);
  return json;
}
