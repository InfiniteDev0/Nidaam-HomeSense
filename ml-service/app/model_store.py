"""Holds the loaded models and swaps them in one step after retraining."""
from __future__ import annotations

import json
from dataclasses import dataclass
from threading import Lock

import joblib

from ml import settings


@dataclass(frozen=True)
class LoadedModels:
    churn: dict
    recommender: dict
    metrics: dict


class ModelStore:
    def __init__(self) -> None:
        self._models: LoadedModels | None = None
        self._lock = Lock()
        self.load_error: str | None = None

    def load(self) -> bool:
        """Read the model files. On failure, whatever is already serving stays in place."""
        try:
            loaded = LoadedModels(churn=joblib.load(settings.CHURN_MODEL_PATH),
                                  recommender=joblib.load(settings.RECOMMENDER_PATH),
                                  metrics=json.loads(settings.METRICS_PATH.read_text(encoding="utf-8")))
        except (OSError, ValueError, EOFError, AttributeError, ImportError) as error:
            self.load_error = f"{type(error).__name__}: {error}"
            return False
        with self._lock:
            self._models = loaded
            self.load_error = None
        return True

    @property
    def current(self) -> LoadedModels | None:
        with self._lock:
            return self._models


store = ModelStore()
