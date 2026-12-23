"""Checks the calculations and the behaviour of the model:  python test_ml.py"""
import json
import unittest

import numpy as np

from features import CATEGORIES, NUMERIC, summarise
from predict import SpoilageModel
from train_model import RESULT_FILE, VERSION

MINUTE = 60


def history(*parts):
    """history((60, 3.0), (30, 6.0)) = one hour at 3 °C, then half an hour at 6 °C, one value per minute."""
    values = [value for minutes, value in parts for _ in range(minutes)]
    return [[i * MINUTE, v] for i, v in enumerate(values)]


class Features(unittest.TestCase):

    def test_calculated_by_hand(self):
        row, known = summarise("DAIRY", 0, 4, 2, history((30, 3.0), (30, 6.0), (30, 3.0), (30, -1.0)))
        self.assertAlmostEqual(row["hours_above"], 0.5, 3)
        self.assertAlmostEqual(row["degree_hours_above"], 1.0, 3)       # 2 °C too warm for half an hour
        self.assertAlmostEqual(row["hours_below"], 0.5, 3)
        self.assertEqual((row["max_above_c"], row["max_below_c"]), (2.0, 1.0))
        self.assertEqual((row["current_above_c"], row["current_below_c"]), (0.0, 1.0))
        self.assertEqual(row["times_outside"], 2)                       # two times it left the range
        self.assertAlmostEqual(known, 2, 3)

    def test_exactly_on_the_limit_is_allowed(self):
        row, _ = summarise("DAIRY", 0, 4, 1, history((30, 4.0), (30, 0.0)))
        self.assertEqual(row["hours_above"] + row["hours_below"], 0)

    def test_a_gap_is_not_counted_as_known(self):
        _, known = summarise("DAIRY", 0, 4, 10, [[0, 6.0], [36000, 3.0]])
        self.assertLess(known, 0.3)

    def test_humidity_only_with_limits(self):
        damp = [[i * MINUTE, 80.0] for i in range(60)]
        with_limits, _ = summarise("FRUIT_VEGETABLE", 13, 14, 1, history((60, 13.5)), damp, 90, 95)
        without, _ = summarise("FRUIT_VEGETABLE", 13, 14, 1, history((60, 13.5)), damp)
        self.assertAlmostEqual(with_limits["humidity_hours_outside"], 1, 3)
        self.assertEqual(without["humidity_hours_outside"], 0)

    def test_no_readings_is_an_error(self):
        with self.assertRaises(ValueError):
            summarise("DAIRY", 0, 4, 1, [])


class Model(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.model = SpoilageModel()

    def ask(self, *parts, category="DAIRY", low=0, high=4, hours=None):
        points = history(*parts)
        return self.model.predict(category, low, high, len(points) / 60 if hours is None else hours, points)

    def test_normal_storage_is_low(self):
        for category, low, high in (("VACCINE_MEDICINE", 2, 8), ("DAIRY", 0, 4), ("FRUIT_VEGETABLE", 13, 14),
                                    ("FISH_MEAT", -1, 2), ("FROZEN", -30, -18)):
            answer = self.ask((360, (low + high) / 2), category=category, low=low, high=high)
            self.assertEqual(answer["riskLevel"], "LOW", category)
            self.assertIn("All known readings were inside", answer["explanation"])

    def test_many_warm_hours_are_high(self):
        answer = self.ask((60, 2.0), (600, 15.0))
        self.assertEqual(answer["riskLevel"], "HIGH")
        self.assertIn("above 4 °C for about 10.0 hours", answer["explanation"])
        self.assertIn("still too warm", answer["explanation"])

    def test_frozen_vaccine_is_not_low(self):
        answer = self.ask((60, 5.0), (300, -4.0), (60, 5.0), category="VACCINE_MEDICINE", low=2, high=8)
        self.assertNotEqual(answer["riskLevel"], "LOW")
        self.assertIn("below 2 °C", answer["explanation"])

    def test_more_problems_never_lower_the_score(self):
        rng = np.random.default_rng(1)
        rows, worse = [], []
        for _ in range(3000):
            row = {"category": rng.choice(CATEGORIES), **{n: float(rng.exponential(3)) for n in NUMERIC}}
            name = rng.choice([n for n, direction in NUMERIC.items() if direction == 1])
            rows.append(row)
            worse.append({**row, name: row[name] + float(rng.exponential(5))})
        self.assertTrue((self.model.scores(worse) >= self.model.scores(rows) - 1e-9).all())

    def test_missing_history_is_mentioned(self):
        self.assertIn("Readings exist for only", self.ask((60, 2.0), hours=48)["explanation"])

    def test_always_marked_as_demonstration(self):
        answer = self.ask((60, 2.0))
        self.assertTrue(answer["demo"])
        self.assertTrue(0 <= answer["riskScore"] <= 1)

    def test_results_belong_to_this_model(self):
        results = json.loads(RESULT_FILE.read_text(encoding="utf-8"))
        self.assertEqual((results["model_version"], self.model.version), (VERSION, VERSION))
        self.assertGreater(results["test"]["macro_f1"], 0.8)
        self.assertGreater(results["test"]["levels"]["HIGH"]["recall"], 0.85)


if __name__ == "__main__":
    unittest.main()
