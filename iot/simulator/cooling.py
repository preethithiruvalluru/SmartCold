"""The cooling rules of SmartCold, the same as in
iot/esp32_code/smartcold_esp32/CoolingController.h. Change both together.

Times are in seconds. A temperature of None means "the sensor gave no value".
"""
from dataclasses import dataclass

AUTO, MANUAL, SAFE = "AUTO", "MANUAL", "SAFE"


@dataclass
class Limits:
    minTempC: float = 2.0
    maxTempC: float = 8.0
    targetTempC: float = 5.0
    coolOnTempC: float = 6.5
    coolOffTempC: float = 4.5
    minOnSeconds: int = 30
    minOffSeconds: int = 30
    recoveryTimeoutSeconds: int = 600
    doorOpenAlertSeconds: int = 120

    def problem(self):
        """None when the settings are safe to use, otherwise what is wrong."""
        if not (self.minTempC >= -55 and self.maxTempC < 85):
            return "temperature out of range"
        if not self.minTempC < self.coolOffTempC < self.coolOnTempC < self.maxTempC:
            return "wrong order of limits"
        if not self.coolOffTempC <= self.targetTempC <= self.coolOnTempC:
            return "target outside the control band"
        if self.minOnSeconds > 86400 or self.minOffSeconds > 86400:
            return "minimum times too long"
        if self.recoveryTimeoutSeconds <= 0 or self.doorOpenAlertSeconds <= 0:
            return "alert times must not be 0"
        return None


class CoolingController:
    READINGS_TO_DECIDE = 3

    def __init__(self, safe_on=300, safe_off=600, manual=900):
        self.safe_on, self.safe_off, self.manual = safe_on, safe_off, manual
        self.limits = Limits()
        self.user_mode = AUTO
        self.reason = "NONE"
        self.cooling = False
        self.sensor_failed = False
        self.cooling_failed = False
        self._temperature = None
        self._bad = self._good = 0
        self._switched_at = self._manual_since = 0
        self._struggling_since = None

    def begin(self, now):
        self.cooling = False
        self._switched_at = now

    @property
    def mode(self):
        return SAFE if self.sensor_failed else self.user_mode

    @property
    def temperature(self):
        return None if self.sensor_failed else self._temperature

    @property
    def outside_limits(self):
        t = self.temperature
        return t is not None and not self.limits.minTempC <= t <= self.limits.maxTempC

    def set_mode(self, wanted, now):
        if self.sensor_failed or wanted == SAFE:
            return
        if wanted == MANUAL and self.user_mode != MANUAL:
            self._manual_since = now
        self.user_mode = wanted

    def update(self, reading, now):
        """Call this for every sensor reading. Returns True when the cooling was switched."""
        before = self.cooling
        self._check_sensor(reading)
        if self.user_mode == MANUAL and int(now - self._manual_since) >= self.manual:
            self.user_mode = AUTO
        if self.sensor_failed:                              # rule 1: fixed cycle
            self.user_mode = AUTO
            self._safe_cycle(now)
        elif self._temperature is not None:
            if self.cooling and self._temperature <= self.limits.minTempC:      # rule 2: too cold
                self._switch(False, "TOO_COLD", now)
            elif self.user_mode == AUTO:                    # rule 4 (rule 3 is request_cooling)
                self._thermostat(now)
        self._watch_recovery(now)
        return self.cooling != before

    def request_cooling(self, on, now):
        """Rule 3: a person asks for ON or OFF. The safety rules still decide."""
        if self.sensor_failed:
            return "SENSOR_FAILED"
        if self.user_mode != MANUAL:
            return "NOT_IN_MANUAL_MODE"
        if on and not self.cooling:
            if self._temperature is None:
                return "SENSOR_FAILED"
            if self._temperature <= self.limits.minTempC:
                return "TOO_COLD"
            if self.seconds_until_start(now) > 0:
                return "MIN_OFF_TIME"
        self._manual_since = now
        if on != self.cooling:
            self._switch(on, "MANUAL", now)
        return "ACCEPTED"

    def seconds_until_start(self, now):
        return 0 if self.cooling else max(0, self.limits.minOffSeconds - int(now - self._switched_at))

    def _check_sensor(self, reading):
        # The DS18B20 reports -127 when it is not connected and 85 when it has not measured yet
        if reading is not None and -55 <= reading < 85:
            self._bad = 0
            self._temperature = reading
            if self.sensor_failed:
                self._good += 1
                if self._good >= self.READINGS_TO_DECIDE:
                    self.sensor_failed = False
        else:
            self._good = 0
            if not self.sensor_failed:
                self._bad += 1
                if self._bad >= self.READINGS_TO_DECIDE:
                    self.sensor_failed = True

    def _thermostat(self, now):
        lasted = int(now - self._switched_at)
        limits = self.limits
        if not self.cooling and self._temperature >= limits.coolOnTempC and lasted >= limits.minOffSeconds:
            self._switch(True, "ABOVE_ON_THRESHOLD", now)
        elif self.cooling and self._temperature <= limits.coolOffTempC and lasted >= limits.minOnSeconds:
            self._switch(False, "BELOW_OFF_THRESHOLD", now)

    def _safe_cycle(self, now):
        wait = (max(self.safe_on, self.limits.minOnSeconds) if self.cooling
                else max(self.safe_off, self.limits.minOffSeconds))
        if int(now - self._switched_at) >= wait:
            self._switch(not self.cooling, "SENSOR_FAILURE_CYCLE", now)

    def _watch_recovery(self, now):
        too_warm = self.temperature is not None and self.temperature > self.limits.maxTempC
        if not too_warm:
            self.cooling_failed = False
        if not too_warm or not self.cooling:
            self._struggling_since = None
        elif self._struggling_since is None:
            self._struggling_since = now
        elif int(now - self._struggling_since) >= self.limits.recoveryTimeoutSeconds:
            self.cooling_failed = True

    def _switch(self, on, reason, now):
        self.cooling = on
        self.reason = reason
        self._switched_at = now
