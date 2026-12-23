"""Trains the spoilage risk model and measures how good it is.

  python train_model.py          uses dataset/simulated_shipments.csv
  python train_model.py --new    creates the simulated data again first

The model gives a score from 0 (low risk) to 1 (high risk). Two limits turn the score into
LOW, MEDIUM or HIGH. The test data is never used for a decision, only for the final result.
"""
import argparse
import json
from pathlib import Path

import joblib
import numpy as np
import pandas as pd
import sklearn
from sklearn.compose import ColumnTransformer
from sklearn.dummy import DummyRegressor
from sklearn.ensemble import HistGradientBoostingRegressor, RandomForestRegressor
from sklearn.linear_model import Ridge
from sklearn.metrics import accuracy_score, confusion_matrix, f1_score, precision_recall_fscore_support
from sklearn.model_selection import StratifiedKFold, cross_val_predict, train_test_split
from sklearn.pipeline import make_pipeline
from sklearn.preprocessing import FunctionTransformer, OneHotEncoder, OrdinalEncoder, StandardScaler

import make_dataset
from features import CATEGORIES, COLUMNS, NUMERIC

HERE = Path(__file__).resolve().parent
MODEL_FILE = HERE / "model" / "spoilage_model.joblib"
RESULT_FILE = HERE / "results.json"
VERSION = "spoilage-sim-1.0"
LEVELS = ["LOW", "MEDIUM", "HIGH"]
SEED = 42


def candidates():
    """Four ways to learn, from very simple to strong."""
    numbers = list(NUMERIC)
    one_hot = ColumnTransformer([
        ("category", OneHotEncoder(categories=[CATEGORIES]), ["category"]),
        ("numbers", make_pipeline(FunctionTransformer(np.log1p), StandardScaler()), numbers)])
    ordinal = ColumnTransformer([
        ("category", OrdinalEncoder(categories=[CATEGORIES]), ["category"]),
        ("numbers", "passthrough", numbers)])
    return {
        "Always the same answer": DummyRegressor(),
        "Linear model": make_pipeline(one_hot, Ridge()),
        "Random forest": make_pipeline(one_hot, RandomForestRegressor(
            n_estimators=150, min_samples_leaf=3, random_state=SEED, n_jobs=-1)),
        # "monotonic": more hours outside the range can never lower the risk
        "Gradient boosting": make_pipeline(ordinal, HistGradientBoostingRegressor(
            max_iter=250, learning_rate=0.06, max_leaf_nodes=15, min_samples_leaf=25, l2_regularization=1.0,
            categorical_features=[0], monotonic_cst=[0, *NUMERIC.values()], random_state=SEED)),
    }


def to_level(score, limits):
    return np.digitize(score, limits)          # 0 = LOW, 1 = MEDIUM, 2 = HIGH


def best_limits(truth, score):
    """The two limits that separate the levels best, found with the training data only."""
    options = [(f1_score(truth, to_level(score, (a, b)), average="macro"), a, b)
               for a in np.arange(0.15, 0.46, 0.01) for b in np.arange(0.55, 0.86, 0.01)]
    _, low, high = max(options)
    return round(float(low), 2), round(float(high), 2)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--new", action="store_true")
    data = make_dataset.main() if parser.parse_args().new or not make_dataset.FILE.exists() \
        else pd.read_csv(make_dataset.FILE)

    level = data["risk_level"].map(LEVELS.index).to_numpy()
    x_train, x_test, y_train, y_test = train_test_split(
        data[COLUMNS], level, test_size=0.2, stratify=level, random_state=SEED)
    print(f"\n{len(x_train)} shipments for training, {len(x_test)} for the final test\n")

    # Compare the methods with 5-fold cross-validation, inside the training data
    folds = list(StratifiedKFold(5, shuffle=True, random_state=SEED).split(x_train, y_train))
    compared, best = {}, None
    print(f"{'Method':<26}{'Accuracy':>10}{'Macro F1':>10}")
    for name, model in candidates().items():
        score = np.clip(cross_val_predict(model, x_train, y_train / 2, cv=folds), 0, 1)
        limits = best_limits(y_train, score)
        guess = to_level(score, limits)
        compared[name] = {"accuracy": round(accuracy_score(y_train, guess), 3),
                          "macro_f1": round(f1_score(y_train, guess, average="macro"), 3)}
        print(f"{name:<26}{compared[name]['accuracy']:>10.3f}{compared[name]['macro_f1']:>10.3f}")
        # Gradient boosting comes last and wins a near tie, because only there more hours
        # outside the range can never lower the risk
        if best is None or compared[name]["macro_f1"] > compared[best[0]]["macro_f1"] - 0.01:
            best = (name, model, limits)

    name, model, limits = best
    model.fit(x_train, y_train / 2)
    guess = to_level(np.clip(model.predict(x_test), 0, 1), limits)
    precision, recall, f1, count = precision_recall_fscore_support(y_test, guess, labels=[0, 1, 2])
    matrix = confusion_matrix(y_test, guess, labels=[0, 1, 2])
    results = {
        "model_version": VERSION,
        "data": "SIMULATED shipments. The results do not show how good the model is for real food or medicine.",
        "method": name,
        "limits": {"medium_from": limits[0], "high_from": limits[1]},
        "training_shipments": len(x_train),
        "test_shipments": len(x_test),
        "cross_validation": compared,
        "test": {
            "accuracy": round(accuracy_score(y_test, guess), 3),
            "macro_f1": round(f1_score(y_test, guess, average="macro"), 3),
            "levels": {l: {"precision": round(precision[i], 3), "recall": round(recall[i], 3), "f1": round(f1[i], 3),
                           "shipments": int(count[i])} for i, l in enumerate(LEVELS)},
            "confusion_matrix": {"rows": "true level", "columns": "predicted level", "order": LEVELS,
                                 "values": matrix.tolist()},
        },
        "scikit_learn": sklearn.__version__,
    }

    print(f"\nChosen: {name}. MEDIUM from score {limits[0]}, HIGH from score {limits[1]}")
    print(f"\nFinal test: accuracy {results['test']['accuracy']}, macro F1 {results['test']['macro_f1']}")
    print(f"{'':<14}" + "".join(f"{'said ' + l:>13}" for l in LEVELS))
    for i, l in enumerate(LEVELS):
        print(f"{'really ' + l:<14}" + "".join(f"{matrix[i][j]:>13}" for j in range(3)))

    MODEL_FILE.parent.mkdir(exist_ok=True)
    typical_swing = float(data.loc[data["risk_level"] == "LOW", "temp_std_c"].median())
    joblib.dump({"model": model, "limits": limits, "version": VERSION, "method": name,
                 "typical_swing": typical_swing, "scikit_learn": sklearn.__version__,
                 "longest_hours": make_dataset.MAX_HOURS}, MODEL_FILE)
    RESULT_FILE.write_text(json.dumps(results, indent=2) + "\n", encoding="utf-8", newline="\n")
    print(f"\nSaved the model in {MODEL_FILE.relative_to(HERE)} and the results in {RESULT_FILE.name}")
    print("Reminder: this model learned from simulated data. Its answers are demonstration results.")


if __name__ == "__main__":
    main()
