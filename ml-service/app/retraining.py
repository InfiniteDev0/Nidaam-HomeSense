"""Runs the training pipeline in the background, one job at a time."""
from __future__ import annotations

import logging
from datetime import datetime, timezone
from threading import Lock, Thread

from ml import pipeline

from .model_store import store
from .schemas import RetrainStatus

log = logging.getLogger("nidaam.retrain")


def _timestamp() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


class RetrainJob:
    def __init__(self) -> None:
        self._lock = Lock()
        self._status = RetrainStatus(state="idle")

    @property
    def status(self) -> RetrainStatus:
        with self._lock:
            return self._status

    def start(self) -> bool:
        with self._lock:
            if self._status.state == "running":
                return False
            self._status = RetrainStatus(state="running", started_at=_timestamp())
        Thread(target=self._run, name="retrain", daemon=True).start()
        return True

    def _run(self) -> None:
        error = None
        try:
            pipeline.run()
            if not store.load():
                error = f"Training finished but the new models could not be loaded: {store.load_error}"
        except Exception as failure:  # noqa: BLE001 - any failure must be reported to the admin page.
            log.exception("Retraining failed")
            error = f"{type(failure).__name__}: {failure}"[:500]
        with self._lock:
            self._status = RetrainStatus(state="failed" if error else "succeeded", started_at=self._status.started_at,
                                         finished_at=_timestamp(), error=error)


job = RetrainJob()
