"""Uses the trained model.

  python predict.py            shows four examples
  python predict.py --check    only checks that the model file fits this computer

The answer is an estimate for a demonstration. It can never prove that a product is safe.
"""
import sys
from pathlib import Path

import joblib
import numpy as np
import pandas as pd
import sklearn

from features import COLUMNS, summarise

MODEL_FILE = Path(__file__).resolve().parent / "model" / "spoilage_model.joblib"
LEVELS = ["LOW", "MEDIUM", "HIGH"]


def in_words(hours):
    minutes = round(hours * 60)
    if minutes < 1:
        return "less than a minute"
    if minutes < 90:
        return f"{minutes} min"
    return f"{hours:.1f} hours" if hours < 48 else f"{hours / 24:.1f} days"


class SpoilageModel:

    def __init__(self, file=MODEL_FILE):
        if not file.exists():
            raise RuntimeError("There is no trained model yet. Run: python train_model.py")
        saved = joblib.load(file)          # only ever open a model file that you trained yourself
        if saved["scikit_learn"] != sklearn.__version__:
            raise RuntimeError("The model was made with another scikit-learn version. Run: python train_model.py")
        self.model, self.limits, self.version = saved["model"], saved["limits"], saved["version"]
        self.typical_swing, self.longest_hours = saved["typical_swing"], saved["longest_hours"]

    def scores(self, rows):
        return np.clip(self.model.predict(pd.DataFrame(rows, columns=COLUMNS)), 0, 1)

    def predict(self, category, min_temp, max_temp, storage_hours, temperatures, **more):
        """The parameters are explained in features.summarise."""
        row, known_hours = summarise(category, min_temp, max_temp, storage_hours, temperatures, **more)
        score, effects = self.explain(row)
        level = LEVELS[int(np.digitize(score, self.limits))]
        return {
            "riskScore": round(score, 4),
            "riskLevel": level,
            "explanation": self.in_sentences(row, effects, min_temp, max_temp, known_hours),
            "features": row,
            "effects": effects,
            "knownHours": round(known_hours, 2),
            "modelVersion": self.version,
            "demo": True,
        }

    def explain(self, row):
        """Asks "what would the score be without this problem?" The difference is the effect of the problem."""
        calm = {"temp_std_c": min(row["temp_std_c"], self.typical_swing), "times_outside": 0}
        without = {
            "too_warm": {"current_above_c": 0, "max_above_c": 0, "hours_above": 0, "degree_hours_above": 0, **calm},
            "too_cold": {"current_below_c": 0, "max_below_c": 0, "hours_below": 0, "degree_hours_below": 0, **calm},
            "humidity": {"humidity_hours_outside": 0},
            "storage_time": {"storage_hours": min(row["storage_hours"], 1)},
        }
        if row["hours_above"] == 0:
            del without["too_warm"]
        if row["hours_below"] == 0:
            del without["too_cold"]
        scores = self.scores([row] + [{**row, **change} for change in without.values()])
        effects = {name: round(max(0.0, float(scores[0] - s)), 4) for name, s in zip(without, scores[1:])}
        return float(scores[0]), effects

    def in_sentences(self, row, effects, min_temp, max_temp, known_hours):
        texts = {
            "too_warm": f"it was above {max_temp:g} °C for about {in_words(row['hours_above'])} "
                        f"(at most {row['max_above_c']:.1f} °C too warm)",
            "too_cold": f"it was below {min_temp:g} °C for about {in_words(row['hours_below'])} "
                        f"(at most {row['max_below_c']:.1f} °C too cold)",
            "humidity": f"the humidity was outside its range for about {in_words(row['humidity_hours_outside'])}",
            "storage_time": f"it has been stored for {in_words(row['storage_hours'])}",
        }
        important = [texts[n] for n, e in sorted(effects.items(), key=lambda item: -item[1]) if e >= 0.03]
        parts = []
        if row["hours_above"] == 0 and row["hours_below"] == 0:
            parts.append(f"All known readings were inside {min_temp:g} to {max_temp:g} °C.")
        if important:
            parts.append("The risk goes up because " + ", and because ".join(important[:3]) + ".")
        else:
            small = [texts[n] for n in ("too_warm", "too_cold") if n in effects]
            if small:
                parts.append("Small problem with little effect: " + ", and ".join(small) + ".")
        if row["current_above_c"] > 0:
            parts.append("The last reading is still too warm.")
        if row["current_below_c"] > 0:
            parts.append("The last reading is still too cold.")
        if known_hours < 0.8 * row["storage_hours"]:
            parts.append(f"Readings exist for only {in_words(known_hours)} of {in_words(row['storage_hours'])}, "
                         "so the real risk may be higher.")
        if row["storage_hours"] > self.longest_hours:
            parts.append(f"The model knows only storage times up to {in_words(self.longest_hours)}.")
        return " ".join(parts)


def examples():
    minutes = np.arange(0, 6 * 60, 5)
    normal = 2.5 + 0.7 * np.sin(minutes / 9)
    door = np.where((minutes > 200) & (minutes < 245), 5.5, normal)
    broken = np.where(minutes > 120, np.minimum(18, 2.5 + (minutes - 120) * 0.12), normal)
    vaccine = np.where((minutes > 100) & (minutes < 280), -1.5, 5.0)
    return {
        "Milk, everything normal": ("DAIRY", 0, 4, normal),
        "Milk, door open for 45 minutes": ("DAIRY", 0, 4, door),
        "Milk, cooling broken for 4 hours": ("DAIRY", 0, 4, broken),
        "Vaccine, too cold for 3 hours": ("VACCINE_MEDICINE", 2, 8, vaccine),
    }, minutes * 60


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    try:
        model = SpoilageModel()
    except RuntimeError as e:
        sys.exit(str(e))
    if "--check" not in sys.argv:
        shipments, seconds = examples()
        for name, (category, low, high, values) in shipments.items():
            answer = model.predict(category, low, high, 6, np.column_stack([seconds, values]), slice_seconds=300)
            print(f"{name}\n   {answer['riskLevel']} risk, score {answer['riskScore'] * 100:.0f} of 100. "
                  f"{answer['explanation']}\n")
        print("Demonstration results from a model that learned from simulated data.")
