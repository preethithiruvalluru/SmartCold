// The cooling rules of SmartCold. They run on the ESP32, so they work without internet.
// There is no hardware code in this file. That makes it possible to test the rules on a computer.
// The simulator uses the same rules in Python: iot/simulator/cooling.py. Change both together.
#pragma once
#include <math.h>
#include <stdint.h>

enum class Mode : uint8_t { AUTO, MANUAL, SAFE };

// Why the cooling was switched
enum class Reason : uint8_t { NONE, ABOVE_ON_THRESHOLD, BELOW_OFF_THRESHOLD, TOO_COLD, MANUAL, SENSOR_FAILURE_CYCLE };

// The answer to a manual ON or OFF request
enum class Answer : uint8_t { ACCEPTED, NOT_IN_MANUAL_MODE, SENSOR_FAILED, TOO_COLD, MIN_OFF_TIME, EXPIRED };

struct Limits {
  // Demonstration values, used only until the server sends the real settings
  float minTempC = 2.0;
  float maxTempC = 8.0;
  float targetTempC = 5.0;
  float coolOnTempC = 6.5;
  float coolOffTempC = 4.5;
  uint32_t minOnSeconds = 30;
  uint32_t minOffSeconds = 30;
  uint32_t recoveryTimeoutSeconds = 600;
  uint32_t doorOpenAlertSeconds = 120;

  // Returns nullptr when the settings are safe to use, otherwise what is wrong
  const char *problem() const {
    if (!(minTempC >= -55 && maxTempC < 85)) return "temperature out of range";
    if (!(minTempC < coolOffTempC && coolOffTempC < coolOnTempC && coolOnTempC < maxTempC)) return "wrong order of limits";
    if (!(targetTempC >= coolOffTempC && targetTempC <= coolOnTempC)) return "target outside the control band";
    if (minOnSeconds > 86400 || minOffSeconds > 86400) return "minimum times too long";
    if (recoveryTimeoutSeconds == 0 || doorOpenAlertSeconds == 0) return "alert times must not be 0";
    return nullptr;
  }

  bool operator==(const Limits &o) const {
    return minTempC == o.minTempC && maxTempC == o.maxTempC && targetTempC == o.targetTempC &&
           coolOnTempC == o.coolOnTempC && coolOffTempC == o.coolOffTempC && minOnSeconds == o.minOnSeconds &&
           minOffSeconds == o.minOffSeconds && recoveryTimeoutSeconds == o.recoveryTimeoutSeconds &&
           doorOpenAlertSeconds == o.doorOpenAlertSeconds;
  }
};

class CoolingController {
 public:
  // One wrong reading can be a loose contact for a moment. Three in a row count as a failure.
  static const int READINGS_TO_DECIDE = 3;

  CoolingController(uint32_t safeOnSeconds, uint32_t safeOffSeconds, uint32_t manualSeconds)
      : safeOnSeconds(safeOnSeconds), safeOffSeconds(safeOffSeconds), manualSeconds(manualSeconds) {}

  // Cooling starts OFF and must wait the minimum OFF time, because we do not know when it last ran
  void begin(uint64_t nowMs) {
    coolingOn = false;
    switchedAt = nowMs;
  }

  void setLimits(const Limits &newLimits) { limits = newLimits; }
  const Limits &currentLimits() const { return limits; }

  void setMode(Mode wanted, uint64_t nowMs) {
    if (failed || wanted == Mode::SAFE) return;  // only the controller itself chooses SAFE
    if (wanted == Mode::MANUAL && userMode != Mode::MANUAL) manualSince = nowMs;
    userMode = wanted;
  }

  // Call this for every sensor reading, about every 2 seconds. NAN means "no value".
  // Returns true when the cooling was switched.
  bool update(float reading, uint64_t nowMs) {
    bool before = coolingOn;
    checkSensor(reading);
    if (userMode == Mode::MANUAL && seconds(manualSince, nowMs) >= manualSeconds) userMode = Mode::AUTO;

    if (failed) {  // rule 1: no temperature, so run a fixed cycle
      userMode = Mode::AUTO;
      safeCycle(nowMs);
    } else if (!isnan(lastTemperature)) {
      if (coolingOn && lastTemperature <= limits.minTempC) {  // rule 2: too cold, OFF at once
        switchTo(false, Reason::TOO_COLD, nowMs);
      } else if (userMode == Mode::AUTO) {  // rule 4 (rule 3 is requestCooling)
        thermostat(nowMs);
      }
    }
    watchRecovery(nowMs);
    return coolingOn != before;
  }

  // Rule 3: a person asks for ON or OFF. The safety rules still decide.
  Answer requestCooling(bool on, uint64_t nowMs) {
    if (failed) return Answer::SENSOR_FAILED;
    if (userMode != Mode::MANUAL) return Answer::NOT_IN_MANUAL_MODE;
    if (on && !coolingOn) {
      if (isnan(lastTemperature)) return Answer::SENSOR_FAILED;
      if (lastTemperature <= limits.minTempC) return Answer::TOO_COLD;
      if (secondsUntilStart(nowMs) > 0) return Answer::MIN_OFF_TIME;
    }
    manualSince = nowMs;  // the time of manual mode starts again
    if (on != coolingOn) switchTo(on, Reason::MANUAL, nowMs);
    return Answer::ACCEPTED;
  }

  // How long the cooling must still rest before it may start
  uint32_t secondsUntilStart(uint64_t nowMs) const {
    if (coolingOn) return 0;
    uint64_t rested = seconds(switchedAt, nowMs);
    return rested >= limits.minOffSeconds ? 0 : (uint32_t)(limits.minOffSeconds - rested);
  }

  bool cooling() const { return coolingOn; }
  Mode mode() const { return failed ? Mode::SAFE : userMode; }
  Reason reason() const { return lastReason; }
  bool sensorFailed() const { return failed; }
  bool coolingFailed() const { return notRecovering; }
  float temperature() const { return failed ? NAN : lastTemperature; }
  bool outsideLimits() const {
    return !failed && !isnan(lastTemperature) &&
           (lastTemperature > limits.maxTempC || lastTemperature < limits.minTempC);
  }

 private:
  static uint64_t seconds(uint64_t sinceMs, uint64_t nowMs) { return (nowMs - sinceMs) / 1000; }

  // The DS18B20 reports -127 when it is not connected and 85 when it has not measured yet
  static bool usable(float value) { return !isnan(value) && value >= -55 && value < 85; }

  void checkSensor(float reading) {
    if (usable(reading)) {
      badReadings = 0;
      lastTemperature = reading;
      if (failed && ++goodReadings >= READINGS_TO_DECIDE) failed = false;
    } else {
      goodReadings = 0;
      if (!failed && ++badReadings >= READINGS_TO_DECIDE) failed = true;
    }
  }

  void thermostat(uint64_t nowMs) {
    uint64_t lasted = seconds(switchedAt, nowMs);
    if (!coolingOn && lastTemperature >= limits.coolOnTempC && lasted >= limits.minOffSeconds) {
      switchTo(true, Reason::ABOVE_ON_THRESHOLD, nowMs);
    } else if (coolingOn && lastTemperature <= limits.coolOffTempC && lasted >= limits.minOnSeconds) {
      switchTo(false, Reason::BELOW_OFF_THRESHOLD, nowMs);
    }
  }

  void safeCycle(uint64_t nowMs) {
    uint32_t onTime = safeOnSeconds > limits.minOnSeconds ? safeOnSeconds : limits.minOnSeconds;
    uint32_t offTime = safeOffSeconds > limits.minOffSeconds ? safeOffSeconds : limits.minOffSeconds;
    if (seconds(switchedAt, nowMs) >= (coolingOn ? onTime : offTime)) {
      switchTo(!coolingOn, Reason::SENSOR_FAILURE_CYCLE, nowMs);
    }
  }

  // Cooling runs, but the temperature stays above the limit for too long
  void watchRecovery(uint64_t nowMs) {
    bool tooWarm = !failed && !isnan(lastTemperature) && lastTemperature > limits.maxTempC;
    if (!tooWarm) notRecovering = false;
    if (!tooWarm || !coolingOn) {
      struggling = false;
    } else if (!struggling) {
      struggling = true;
      strugglingSince = nowMs;
    } else if (seconds(strugglingSince, nowMs) >= limits.recoveryTimeoutSeconds) {
      notRecovering = true;
    }
  }

  void switchTo(bool on, Reason why, uint64_t nowMs) {
    coolingOn = on;
    lastReason = why;
    switchedAt = nowMs;
  }

  const uint32_t safeOnSeconds, safeOffSeconds, manualSeconds;
  Limits limits;
  Mode userMode = Mode::AUTO;
  Reason lastReason = Reason::NONE;
  bool coolingOn = false;
  bool failed = false;
  bool struggling = false;
  bool notRecovering = false;
  int badReadings = 0;
  int goodReadings = 0;
  float lastTemperature = NAN;
  uint64_t switchedAt = 0;
  uint64_t manualSince = 0;
  uint64_t strugglingSince = 0;
};
