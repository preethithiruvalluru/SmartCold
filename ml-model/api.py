"""Small web service around the model. Only the SmartCold backend calls it.

  python -m uvicorn api:app --port 8090        then open http://127.0.0.1:8090/docs
"""
import json
import os
import secrets
from pathlib import Path
from typing import Annotated, Literal

from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, ConfigDict, Field, model_validator
from pydantic.alias_generators import to_camel

from predict import SpoilageModel

RESULT_FILE = Path(__file__).resolve().parent / "results.json"
Celsius = Annotated[float, Field(ge=-60, le=90)]
Percent = Annotated[float, Field(ge=0, le=100)]
Seconds = Annotated[float, Field(ge=0)]


class PredictionRequest(BaseModel):
    """The history of one shipment, as [seconds since the start, value], oldest first."""
    model_config = ConfigDict(alias_generator=to_camel, extra="forbid", allow_inf_nan=False)

    category: Literal["VACCINE_MEDICINE", "DAIRY", "FRUIT_VEGETABLE", "FISH_MEAT", "FROZEN"]
    min_temp_c: Celsius
    max_temp_c: Celsius
    min_humidity_pct: Percent | None = None
    max_humidity_pct: Percent | None = None
    storage_hours: float = Field(ge=0, le=24 * 3660)
    slice_seconds: int = Field(ge=1, le=86400)
    temperatures: list[tuple[Seconds, Celsius]] = Field(min_length=1, max_length=20000)
    humidities: list[tuple[Seconds, Percent]] = Field(default=[], max_length=20000)

    @model_validator(mode="after")
    def in_order(self):
        if self.min_temp_c >= self.max_temp_c:
            raise ValueError("minTempC must be below maxTempC")
        for name in ("temperatures", "humidities"):
            times = [point[0] for point in getattr(self, name)]
            if any(b <= a for a, b in zip(times, times[1:])):
                raise ValueError(f"{name} must be in the order of time")
        return self


app = FastAPI(title="SmartCold spoilage risk", version="1.0",
              description="Demonstration model, trained with simulated data. It never proves that a product is safe.")
model = SpoilageModel()


def check_key(x_smartcold_key: Annotated[str, Header()] = ""):
    """Online, everybody can reach this service. With SMARTCOLD_ML_KEY set, only our backend gets answers."""
    key = os.environ.get("SMARTCOLD_ML_KEY", "")
    if key and not secrets.compare_digest(x_smartcold_key.encode(), key.encode()):
        raise HTTPException(401, "Wrong or missing key")


@app.get("/health")
def health():
    return {"status": "UP", "modelVersion": model.version}


@app.post("/predict", dependencies=[Depends(check_key)])
def predict(r: PredictionRequest):
    try:
        return model.predict(r.category, r.min_temp_c, r.max_temp_c, r.storage_hours, r.temperatures,
                             humidities=r.humidities, min_humidity=r.min_humidity_pct,
                             max_humidity=r.max_humidity_pct, slice_seconds=r.slice_seconds)
    except ValueError as e:
        raise HTTPException(422, str(e)) from e


@app.get("/model", dependencies=[Depends(check_key)])
def model_info():
    """How the model was trained and tested. The website shows it."""
    return json.loads(RESULT_FILE.read_text(encoding="utf-8"))
