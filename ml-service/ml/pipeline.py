"""End-to-end training run. Usage: python -m ml.pipeline"""
from __future__ import annotations

import json
import os
import tempfile
from datetime import datetime, timezone
from pathlib import Path

import joblib

from . import settings, train_churn, train_recommender
from .data_access import load_interactions, load_products, load_raw
from .data_cleaning import clean_raw


def _write_atomically(path: Path, write) -> None:
    """Write to a temporary file, then rename, so the API never reads a half-written model."""
    path.parent.mkdir(parents=True, exist_ok=True)
    handle, temporary = tempfile.mkstemp(dir=path.parent, suffix=".tmp")
    os.close(handle)
    try:
        write(temporary)
        os.replace(temporary, path)
    finally:
        if os.path.exists(temporary):
            os.remove(temporary)


def _write_text(path: Path, content: str) -> None:
    def writer(target: str) -> None:
        Path(target).write_text(content, encoding="utf-8")
    _write_atomically(path, writer)


def run() -> dict:
    now = datetime.now(timezone.utc).replace(tzinfo=None, second=0, microsecond=0)

    print("Loading and cleaning data...")
    raw = clean_raw(load_raw())
    print(f"  {len(raw.customers)} customers, {len(raw.orders)} orders, {len(raw.sessions)} sessions")

    print("Training churn model...")
    churn_bundle, churn_metrics = train_churn.train(raw, now)
    print(f"  {churn_metrics['algorithm']}: ROC-AUC {churn_metrics['roc_auc']}, accuracy {churn_metrics['accuracy']}, "
          f"precision {churn_metrics['precision']}, recall {churn_metrics['recall']}")

    print("Training recommender...")
    recommender, reco_metrics = train_recommender.train(load_interactions(), load_products(), now)
    reco_version = reco_metrics.pop("_version")
    print(f"  {reco_metrics['algorithm']}: Precision@{reco_metrics['k']} {reco_metrics['precision_at_k']} "
          f"(popularity baseline {reco_metrics['baseline_precision_at_k']})")

    _write_atomically(settings.CHURN_MODEL_PATH, lambda target: joblib.dump(churn_bundle, target))
    _write_atomically(settings.RECOMMENDER_PATH, lambda target: joblib.dump({"model": recommender, "version": reco_version}, target))
    metrics = {"churn": churn_metrics, "recommender": reco_metrics}
    _write_text(settings.METRICS_PATH, json.dumps(metrics, indent=2))

    summary = {"trained_at": churn_metrics["trained_at"], "churn_version": churn_metrics["model_version"], "reco_version": reco_version,
               "algorithm": churn_metrics["algorithm"], "roc_auc": churn_metrics["roc_auc"], "accuracy": churn_metrics["accuracy"],
               "precision": churn_metrics["precision"], "recall": churn_metrics["recall"],
               "precision_at_k": reco_metrics["precision_at_k"], "k": reco_metrics["k"]}
    with settings.HISTORY_PATH.open("a", encoding="utf-8") as history:
        history.write(json.dumps(summary) + "\n")
    print(f"Models written to {settings.MODEL_DIR}")
    return metrics


if __name__ == "__main__":
    run()
