# Phase 6: Spoilage prediction and predictive maintenance

## 1. Objective

- A machine learning model estimates the **spoilage risk** of every active shipment: Low, Medium or High, with the reasons.
- Simple rules notice when a **cooling unit gets weaker**, before it fails.

> **Important:** the model learned from **simulated** shipments. Its results are a demonstration. It cannot decide whether real food or medicine is safe. The website shows this note next to every prediction.

## 2. Requirements

| Needed | Status |
|---|---|
| Phases 2 to 5 | Done. The backend and website were changed, so stop them and start them again |
| Python 3.13 | Installed |
| Python libraries (scikit-learn 1.8.0, pandas, FastAPI, uvicorn) | Installed. On another computer `run_ml.cmd` downloads them |
| Database | No change. You do **not** need to rebuild it |

## 3. Folder structure

```
SmartCold/
  ml-model/
    run_ml.cmd              starts the prediction service (port 8090)
    make_dataset.py         creates 8,000 simulated shipments
    features.py             turns a temperature history into 13 numbers
    train_model.py          compares four methods, trains and tests the best one
    predict.py              risk level, score and reasons for one shipment
    api.py                  small web service for the backend
    test_ml.py              12 tests
    requirements.txt        list of libraries
    results.json            test results of the model
    dataset/                the training data (CSV)
    model/                  the trained model, created on each computer
  backend/.../service/
    MlClient.java           calls the prediction service
    SpoilageService.java    checks active shipments every 5 minutes
    MaintenanceRules.java   rules for the cooling units
    MaintenanceService.java checks all units and opens alerts
  frontend/src/pages/
    SpoilageRisk.jsx        risk, reasons, "Check now", results of the model
    Devices.jsx             panel "Health of the cooling units"
```

## 4. How it works

**MySQL readings → backend (`SpoilageService`) → Python service → risk and reasons → MySQL → website and alerts**

1. Every 5 minutes the backend takes the readings of each active shipment, from its start until now.
2. The Python service calculates 13 values from them, for example the hours above the limit, the highest temperature, the storage time and the product type.
3. The model gives a score from 0 to 1 and a level. The service also calculates how much each value raised the risk.
4. The backend saves the result. At **High** it opens one alert.

### The model

| Step | What we did |
|---|---|
| Data | 8,000 simulated shipments with open doors, broken cooling and power cuts. 5 product groups |
| Split | 6,400 for training, 1,600 only for the test |
| Comparison (macro F1) | Always the same answer 0.236, linear model 0.779, Random Forest 0.878, Gradient Boosting 0.878 |
| Chosen | **Gradient Boosting** |
| Test result | Accuracy **90.4 %**, macro F1 0.872. It found 385 of 423 High shipments. Only 1 High shipment was called Low |

**Why not only accuracy?** More than half of the shipments are Low. A model that always says "Low" has 54.7 % accuracy and is useless. Macro F1 counts all three levels equally.

**One more rule inside the model:** more hours above the limit can never lower the risk. Without this rule, a model can learn strange exceptions from random noise.

### Predictive maintenance (rules, not machine learning)

The last 3 cooling runs of a unit are compared with its own earlier runs. At least 8 earlier runs are needed. Until then the website shows **Learning**.

| Finding | Rule |
|---|---|
| Cools more slowly | The speed is 60 % of the usual speed or less |
| Runs longer | 1.8 times the usual time or more |
| Starts more often | The time between two starts is half of the usual time or less |
| Limits not kept | The temperature left the limits 3 times or more in 24 hours |
| Cooling failure | There was a cooling failure alert |

We use rules here because there is no data of real broken machines, and because everybody can check a rule.

After somebody changes the settings of a unit, it learns again, because the old runs can no longer be compared.

## 5. Complete code

Read the files in this order: `features.py` → `make_dataset.py` → `train_model.py` → `predict.py` → `api.py` → `MlClient.java` → `SpoilageService.java` → `MaintenanceRules.java`.

## 6. Installation

Nothing to do on this laptop. The first start of `run_ml.cmd` on another computer downloads the libraries and trains the model.

## 7. Run it

1. Close all old SmartCold windows.
2. Double-click `start_all.cmd`. Now **five** windows open. The new one is **SmartCold predictions**.
3. Type the database password in the window **SmartCold backend**. When it asks for the Claude API key, press **Enter** (that is Phase 7).
4. Open <http://localhost:5173> and log in as `admin@smartcold.example`.

Train the model again yourself (optional), in a terminal in the folder `ml-model`:

```
python make_dataset.py
python train_model.py
```

## 8. Expected output

Window **SmartCold predictions**: `Uvicorn running on http://127.0.0.1:8090`

Page **Spoilage risk**: each active shipment has a level, a score, a sentence such as "The risk goes up because it was above 4 °C for about 5.7 hours", bars with the reasons, and the note about simulated data.

Page **Devices**: the panel **Health of the cooling units** shows Good, Check or Learning.

## 9. Test it

| Do this | Expected |
|---|---|
| **Spoilage risk** → **Check now** | A new result with the present time |
| Simulator: `temp 1 16`, then `cooling 1 broken`. Wait some minutes, then **Check now** for SHP-1001 | The score rises, and the reasons name the temperature above the limit |
| Close the window **SmartCold predictions**, then **Check now** | "The prediction service does not answer". The rest of the website works |
| Terminal in `ml-model`: `python test_ml.py` | `Ran 12 tests` and `OK` |

**Test the maintenance check.** With real times this needs hours, so let the simulated time run faster. Close the simulator window and run in a terminal in `iot\simulator`:

```
python simulator.py --speed 20
```

On **Temperature control**, set the shortest ON and OFF time of the *Vaccine cold room* to 5 seconds. After about 11 cooling runs (some minutes) the state changes from Learning to Good. Then type `cooling 1 weak`. After 3 more runs the state is **Check**: "It cools more slowly than usual", and an alert opens. The rooms warm up and cool down faster than in reality, so use this only for the demonstration.

## 10. If something goes wrong

| Problem | What to do |
|---|---|
| "The prediction service does not answer" | Start `ml-model\run_ml.cmd` |
| "Only one usage of each socket address" | The service is already running in another window |
| `run_ml.cmd`: the download failed | Check the internet connection and start it again |
| No prediction for a shipment | Only active shipments with temperature readings are checked |
| A unit stays on **Learning** | It needs 11 complete cooling runs since the last change of its settings |

## 11. What was tested, and what was not

| Tested | Result |
|---|---|
| Model with 1,600 shipments that it had never seen | 90.4 % correct |
| Python service | 12 tests |
| Backend: automatic check, roles, alert only once, service stopped | 25 checks with a separate test database |
| Weak cooling unit in a long simulation | Found after 3 runs. No false alarm for a healthy unit |

**Not tested:** real products. For real use you need measured data with laboratory results, and an expert must check the model.

## 12. Viva questions

- **Why simulated data?** There is no public data with temperature histories and confirmed spoilage for our products. The method stays the same when real data exists.
- **What does 90 % accuracy mean here?** The model learned our simulation well. It does not mean that 90 % of real spoilage is found.
- **What is a feature?** A number that the model uses, such as "hours above the limit".
- **Why do training and live system use the same `features.py`?** If the numbers were calculated differently, the model would give wrong answers without any error.
- **Why is the test data separate?** A model can remember its training data. Only new data shows whether it learned the pattern.
- **What is Gradient Boosting?** Many small decision trees, one after the other. Each tree corrects the mistakes of the earlier ones.
- **Why is a missed High worse than a false alarm?** A false alarm costs a check. A missed one can harm people. So we look at how many High shipments were found, not only at the accuracy.
