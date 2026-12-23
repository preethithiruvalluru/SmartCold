"""Tests of the cooling rules. Run:  python test_cooling.py"""
import unittest

from cooling import AUTO, MANUAL, SAFE, CoolingController, Limits


class CoolingTest(unittest.TestCase):
    """Limits: 2 to 8 degrees, ON at 6.5, OFF at 4.5, minimum times 30 seconds."""

    def setUp(self):
        self.now = 1000
        self.c = CoolingController(safe_on=60, safe_off=120, manual=900)
        self.c.begin(self.now)

    def read(self, temperature, seconds=2):
        """Lets time pass and gives one reading."""
        self.now += seconds
        return self.c.update(temperature, self.now)

    def start_cooling(self):
        self.read(7, 60)
        self.assertTrue(self.c.cooling)

    def test_switches_on_and_off_at_different_temperatures(self):
        self.read(6.4, 60)
        self.assertFalse(self.c.cooling)
        self.read(6.5)
        self.assertTrue(self.c.cooling)
        self.assertEqual(self.c.reason, "ABOVE_ON_THRESHOLD")
        self.read(4.6, 60)
        self.assertTrue(self.c.cooling, "between OFF and ON nothing changes")
        self.read(4.5)
        self.assertFalse(self.c.cooling)
        self.assertEqual(self.c.reason, "BELOW_OFF_THRESHOLD")

    def test_waits_the_minimum_off_time_after_power_up(self):
        self.read(9, 10)
        self.assertFalse(self.c.cooling)
        self.read(9, 20)
        self.assertTrue(self.c.cooling)

    def test_keeps_the_minimum_on_time(self):
        self.start_cooling()
        self.read(4, 10)
        self.assertTrue(self.c.cooling)
        self.read(4, 20)
        self.assertFalse(self.c.cooling)

    def test_too_cold_stops_cooling_at_once(self):
        self.start_cooling()
        self.read(2, 1)
        self.assertFalse(self.c.cooling)
        self.assertEqual(self.c.reason, "TOO_COLD")

    def test_one_wrong_reading_is_ignored(self):
        self.read(5, 60)
        self.read(-127)
        self.read(85)
        self.assertFalse(self.c.sensor_failed)
        self.assertEqual(self.c.temperature, 5)

    def test_failed_sensor_starts_the_safe_cycle(self):
        self.read(5, 60)
        for wrong in (None, -127, 85):
            self.read(wrong)
        self.assertEqual(self.c.mode, SAFE)
        self.assertIsNone(self.c.temperature)
        self.read(None, 120)
        self.assertTrue(self.c.cooling)
        self.assertEqual(self.c.reason, "SENSOR_FAILURE_CYCLE")
        self.read(None, 59)
        self.assertTrue(self.c.cooling)
        self.read(None, 1)
        self.assertFalse(self.c.cooling)

    def test_returns_to_automatic_when_the_sensor_works_again(self):
        self.c.set_mode(MANUAL, self.now)
        for _ in range(3):
            self.read(None)
        self.read(5)
        self.read(5)
        self.assertEqual(self.c.mode, SAFE)
        self.read(5)
        self.assertEqual(self.c.mode, AUTO)

    def test_manual_requests_need_manual_mode(self):
        self.read(5, 60)
        self.assertEqual(self.c.request_cooling(True, self.now), "NOT_IN_MANUAL_MODE")

    def test_manual_on_and_off(self):
        self.read(5, 60)
        self.c.set_mode(MANUAL, self.now)
        self.assertEqual(self.c.request_cooling(True, self.now), "ACCEPTED")
        self.read(3, 60)
        self.assertTrue(self.c.cooling, "manual mode ignores the OFF temperature")
        self.assertEqual(self.c.request_cooling(False, self.now), "ACCEPTED")
        self.read(7.5, 20)
        self.assertFalse(self.c.cooling, "manual mode ignores the ON temperature")
        self.assertEqual(self.c.request_cooling(True, self.now), "MIN_OFF_TIME")
        self.assertEqual(self.c.seconds_until_start(self.now), 10)

    def test_manual_mode_cannot_freeze_the_goods(self):
        self.read(5, 60)
        self.c.set_mode(MANUAL, self.now)
        self.c.request_cooling(True, self.now)
        self.read(1.9)
        self.assertFalse(self.c.cooling)
        self.now += 60
        self.assertEqual(self.c.request_cooling(True, self.now), "TOO_COLD")

    def test_manual_mode_ends_by_itself(self):
        self.read(5, 60)
        self.c.set_mode(MANUAL, self.now)
        self.read(5, 899)
        self.assertEqual(self.c.mode, MANUAL)
        self.read(5, 1)
        self.assertEqual(self.c.mode, AUTO)

    def test_reports_that_cooling_does_not_help(self):
        self.start_cooling()
        self.read(9)
        self.read(9, 599)
        self.assertFalse(self.c.cooling_failed)
        self.read(9, 1)
        self.assertTrue(self.c.cooling_failed)
        self.read(7.9)
        self.assertFalse(self.c.cooling_failed)

    def test_refuses_dangerous_settings(self):
        self.assertIsNone(Limits().problem())
        self.assertIsNotNone(Limits(coolOnTempC=9).problem())
        self.assertIsNotNone(Limits(coolOffTempC=1).problem())
        self.assertIsNotNone(Limits(targetTempC=7).problem())
        self.assertIsNotNone(Limits(maxTempC=float("nan")).problem())


if __name__ == "__main__":
    unittest.main()
