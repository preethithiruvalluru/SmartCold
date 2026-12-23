"""Creates the training data: 8,000 SIMULATED shipments.

There is no public dataset with sensor histories and confirmed spoilage for these products.
So this program invents shipments: a temperature curve with doors, broken cooling and power cuts,
and a "hidden damage" value that grows faster when the product is too warm or too cold.

IMPORTANT: the numbers in PRODUCTS are assumptions for a demonstration. They are not scientific
shelf-life values and must not be used to judge real food or medicine.
"""
from pathlib import Path

import numpy as np
import pandas as pd
from scipy.signal import lfilter

from features import COLUMNS, summarise

FILE = Path(__file__).resolve().parent / "dataset" / "simulated_shipments.csv"
STEP_S = 300                      # one reading every 5 minutes
MAX_HOURS = 720                   # the longest shipment lasts 30 days
LEVELS = ["LOW", "MEDIUM", "HIGH"]

# Allowed range; good_hours = hours until the damage is 1.0 at the target temperature; heat = how many
# times faster at +10 °C; cold = damage per degree-hour below the range; dry = damage per hour of wrong humidity
PRODUCTS = {
    "VACCINE_MEDICINE": dict(low=2, high=8, good_hours=6000, heat=6.0, extra=0.020, cold=0.150, dry=0),
    "DAIRY": dict(low=0, high=4, good_hours=600, heat=4.0, extra=0.030, cold=0.010, dry=0),
    "FRUIT_VEGETABLE": dict(low=13, high=14, good_hours=700, heat=2.5, extra=0.008, cold=0.020, dry=0.008),
    "FISH_MEAT": dict(low=-1, high=2, good_hours=330, heat=4.5, extra=0.045, cold=0.006, dry=0),
    "FROZEN": dict(low=-30, high=-18, good_hours=9000, heat=2.0, extra=0.025, cold=0.0, dry=0),
}


def temperature_curve(rng, product, count):
    """A normal thermostat curve, plus a random number of problems."""
    low, high = product["low"], product["high"]
    width = high - low
    target = low + width * rng.uniform(0.4, 0.6)
    swing = width * rng.uniform(0.05, 0.22)
    t = np.arange(count)
    air = target + swing * np.sin(2 * np.pi * t / rng.uniform(5, 16) + rng.uniform(0, 6))
    air += rng.normal(0, 0.05 + 0.02 * width, count)

    if rng.random() < 0.72:       # the other shipments have no problem at all
        for _ in range(rng.integers(1, 6)):
            kind = rng.choice(["door", "cooling", "power", "too_cold", "drift"], p=[0.35, 0.2, 0.15, 0.15, 0.15])
            begin = rng.integers(0, count)
            if kind == "door":
                size, length = rng.uniform(1, 7), rng.integers(1, 10)
            elif kind in ("cooling", "power"):
                size, length = rng.uniform(1.5, 14), rng.integers(6, 90)
            elif kind == "too_cold":
                size, length = -rng.uniform(1, 8), rng.integers(3, 60)
            else:
                size, length = rng.uniform(0.3, 0.9) * width + 0.5, rng.integers(40, 400)
            shape = np.zeros(count)
            shape[begin:begin + length] = size
            air += lfilter([0.18], [1, -0.82], shape)      # warms up and cools down slowly
    return np.clip(air, -40, 35)


def one_shipment(rng):
    category = rng.choice(list(PRODUCTS))
    product = PRODUCTS[category]
    storage_hours = float(np.exp(rng.uniform(np.log(1), np.log(MAX_HOURS))))
    count = max(6, int(storage_hours * 3600 / STEP_S))
    air = temperature_curve(rng, product, count)

    # Hidden from the model: the goods react later than the air, and every batch is different
    lag = np.exp(-STEP_S / 3600 / rng.uniform(0.2, 1.5))
    goods = lfilter([1 - lag], [1, -lag], air, zi=[lag * air[0]])[0]
    hours = STEP_S / 3600
    middle = (product["low"] + product["high"]) / 2
    speed = product["heat"] ** ((goods - middle) / 10)
    too_warm = np.maximum(goods - product["high"], 0)
    too_cold = np.maximum(product["low"] - goods, 0)
    damage = (speed.sum() * hours / product["good_hours"]
              + (product["extra"] * too_warm ** 1.2).sum() * hours
              + (product["cold"] * too_cold).sum() * hours)

    humidity, limits = [], (None, None)
    t = np.arange(count) * STEP_S
    if product["dry"]:
        limits = (90, 95)
        damp = 92.5 + rng.normal(0, 0.8, count)
        if rng.random() < 0.4:
            begin, length = rng.integers(0, count), rng.integers(6, 300)
            damp[begin:begin + length] += rng.choice([-1, 1]) * rng.uniform(3, 15)
        damp = np.clip(damp, 0, 99)
        damage += product["dry"] * ((damp < 90) | (damp > 95)).sum() * hours * 0.5
        humidity = np.column_stack([t, damp])

    damage = damage * rng.lognormal(0, 0.25) + max(0, rng.normal(0, 0.03))

    # Real sensors sometimes miss a part of the history
    keep = np.ones(count, dtype=bool)
    if count > 40 and rng.random() < 0.25:
        gap = rng.integers(3, max(4, count // 6))
        begin = rng.integers(0, count - gap)
        keep[begin:begin + gap] = False
    measured = np.round(air + rng.normal(0, 0.05, count), 2)
    row, _ = summarise(category, product["low"], product["high"], storage_hours,
                       np.column_stack([t, measured])[keep], humidity, *limits, slice_seconds=STEP_S)
    row["risk_level"] = LEVELS[int(damage >= 0.2) + int(damage >= 0.7)]
    return row


def main(count=8000, seed=42):
    rng = np.random.default_rng(seed)
    data = pd.DataFrame([one_shipment(rng) for _ in range(count)], columns=[*COLUMNS, "risk_level"])
    FILE.parent.mkdir(exist_ok=True)
    data.to_csv(FILE, index=False, lineterminator="\n")
    print(f"Saved {len(data)} simulated shipments in {FILE}")
    print(data["risk_level"].value_counts().reindex(LEVELS).to_string())
    return data


if __name__ == "__main__":
    main()
