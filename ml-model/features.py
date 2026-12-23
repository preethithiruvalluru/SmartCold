"""Turns a temperature history into the numbers that the model uses.

Training and the live system both use this one file. So the model always sees numbers
that were calculated in the same way.
"""
import numpy as np

CATEGORIES = ["VACCINE_MEDICINE", "DAIRY", "FRUIT_VEGETABLE", "FISH_MEAT", "FROZEN"]

# Name, and whether a higher value may only raise the risk (1) or may do both (0)
NUMERIC = {
    "storage_hours": 1,
    "current_above_c": 1,
    "current_below_c": 1,
    "max_above_c": 1,
    "max_below_c": 1,
    "hours_above": 1,
    "hours_below": 1,
    "degree_hours_above": 1,
    "degree_hours_below": 1,
    "times_outside": 1,
    "temp_std_c": 0,
    "humidity_hours_outside": 1,
}
COLUMNS = ["category", *NUMERIC]

# A reading counts until the next one, but never longer than this. A longer gap means "we do not know".
LONGEST_STEP_S = 15 * 60


def durations(seconds, last_step):
    """How long each reading counts, in hours."""
    steps = np.diff(seconds, append=seconds[-1] + last_step)
    return np.clip(steps, 0, LONGEST_STEP_S) / 3600


def summarise(category, min_temp, max_temp, storage_hours, temperatures, humidities=(),
              min_humidity=None, max_humidity=None, slice_seconds=60):
    """temperatures and humidities are lists of [seconds since the start, value], oldest first."""
    if category not in CATEGORIES:
        raise ValueError(f"Unknown product category {category}")
    series = np.asarray(temperatures, dtype=float)
    if series.ndim != 2 or len(series) == 0:
        raise ValueError("There are no temperature readings")
    seconds, values = series[:, 0], series[:, 1]
    hours = durations(seconds, slice_seconds)
    above, below = np.maximum(values - max_temp, 0), np.maximum(min_temp - values, 0)
    outside = (above > 0) | (below > 0)

    row = {
        "category": category,
        "storage_hours": storage_hours,
        "current_above_c": above[-1],
        "current_below_c": below[-1],
        "max_above_c": above.max(),
        "max_below_c": below.max(),
        "hours_above": hours[above > 0].sum(),
        "hours_below": hours[below > 0].sum(),
        "degree_hours_above": (above * hours).sum(),
        "degree_hours_below": (below * hours).sum(),
        "times_outside": int(outside[0]) + int((outside[1:] & ~outside[:-1]).sum()),
        "temp_std_c": values.std(),
        "humidity_hours_outside": 0.0,
    }
    if len(humidities) and (min_humidity is not None or max_humidity is not None):
        damp = np.asarray(humidities, dtype=float)
        low = -np.inf if min_humidity is None else min_humidity
        high = np.inf if max_humidity is None else max_humidity
        wrong = (damp[:, 1] < low) | (damp[:, 1] > high)
        row["humidity_hours_outside"] = durations(damp[:, 0], slice_seconds)[wrong].sum()

    row = {name: value if name == "category" else round(float(value), 4) for name, value in row.items()}
    known_hours = float(hours.sum())
    return row, known_hours
