"""Train and evaluate the churn model with out-of-time validation.

Snapshots are taken at 90-day intervals, each labelled by what happened in the 90
days that followed. The most recent labelled snapshot is the test set, the one
before it calibrates probabilities, and the older ones train the models. The model
is therefore always judged on a period it never saw.
"""
from __future__ import annotations

from datetime import datetime, timedelta

import numpy as np
import pandas as pd
from sklearn.calibration import CalibratedClassifierCV
from sklearn.compose import ColumnTransformer
from sklearn.ensemble import HistGradientBoostingClassifier, RandomForestClassifier
from sklearn.frozen import FrozenEstimator
from sklearn.impute import SimpleImputer
from sklearn.inspection import permutation_importance
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import (accuracy_score, average_precision_score, brier_score_loss, confusion_matrix, f1_score,
                             precision_score, recall_score, roc_auc_score, roc_curve)
from sklearn.model_selection import GroupKFold
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import OneHotEncoder, StandardScaler

from . import settings
from .data_access import RawData
from .feature_engineering import (ALL_FEATURES, CATEGORICAL_FEATURES, FEATURE_LABELS, NUMERIC_FEATURES, active_population,
                                  build_features, churn_labels)

HORIZON = settings.CHURN_HORIZON_DAYS
TRAIN_SNAPSHOT_OFFSETS = (HORIZON * 3, HORIZON * 4, HORIZON * 5)
CALIBRATION_OFFSET = HORIZON * 2
TEST_OFFSET = HORIZON


def preprocessor() -> ColumnTransformer:
    numeric = Pipeline([("impute", SimpleImputer(strategy="median")), ("scale", StandardScaler())])
    categorical = Pipeline([
        ("impute", SimpleImputer(strategy="constant", fill_value="Unknown")),
        ("encode", OneHotEncoder(handle_unknown="infrequent_if_exist", min_frequency=10, sparse_output=False)),
    ])
    return ColumnTransformer([("num", numeric, NUMERIC_FEATURES), ("cat", categorical, CATEGORICAL_FEATURES)])


def candidate_models() -> dict[str, Pipeline]:
    models = {
        "Logistic Regression": LogisticRegression(C=0.5, max_iter=2000, class_weight="balanced"),
        "Random Forest": RandomForestClassifier(n_estimators=300, min_samples_leaf=5, class_weight="balanced_subsample",
                                                n_jobs=-1, random_state=42),
        "Gradient Boosting": HistGradientBoostingClassifier(max_depth=4, learning_rate=0.05, max_iter=250,
                                                            l2_regularization=1.0, random_state=42),
    }
    return {name: Pipeline([("prep", preprocessor()), ("model", estimator)]) for name, estimator in models.items()}


def snapshot(raw: RawData, as_of: datetime) -> tuple[pd.DataFrame, pd.Series]:
    """Features and labels for customers who could still churn at `as_of`."""
    features = build_features(raw, as_of)
    keep = active_population(features)
    features = features[keep]
    labels = churn_labels(raw, as_of).reindex(features.index).astype(int)
    return features, labels


def _stack(raw: RawData, dates: list[datetime]) -> tuple[pd.DataFrame, pd.Series, np.ndarray]:
    frames, targets, groups = [], [], []
    for as_of in dates:
        features, labels = snapshot(raw, as_of)
        frames.append(features)
        targets.append(labels)
        groups.append(features.index.to_numpy())
    return pd.concat(frames), pd.concat(targets), np.concatenate(groups)


def _cross_validate(models: dict[str, Pipeline], X: pd.DataFrame, y: pd.Series, groups: np.ndarray) -> list[dict]:
    """Compare candidates. Folds are grouped so one customer never spans train and validation."""
    results = []
    for name, pipeline in models.items():
        scores = []
        for train_idx, valid_idx in GroupKFold(n_splits=5).split(X, y, groups):
            pipeline.fit(X.iloc[train_idx], y.iloc[train_idx])
            scores.append(roc_auc_score(y.iloc[valid_idx], pipeline.predict_proba(X.iloc[valid_idx])[:, 1]))
        results.append({"name": name, "cv_roc_auc": round(float(np.mean(scores)), 4), "cv_std": round(float(np.std(scores)), 4)})
    return sorted(results, key=lambda r: -r["cv_roc_auc"])


def _downsample_curve(fpr: np.ndarray, tpr: np.ndarray, points: int = 60) -> list[list[float]]:
    if len(fpr) <= points:
        positions = np.arange(len(fpr))
    else:
        positions = np.unique(np.linspace(0, len(fpr) - 1, points).astype(int))
    return [[round(float(fpr[i]), 4), round(float(tpr[i]), 4)] for i in positions]


def train(raw: RawData, now: datetime) -> tuple[dict, dict]:
    """Return (bundle to persist, metrics to publish)."""
    train_dates = [now - timedelta(days=d) for d in TRAIN_SNAPSHOT_OFFSETS]
    X_train, y_train, groups = _stack(raw, train_dates)
    X_cal, y_cal = snapshot(raw, now - timedelta(days=CALIBRATION_OFFSET))
    test_date = now - timedelta(days=TEST_OFFSET)
    X_test, y_test = snapshot(raw, test_date)

    models = candidate_models()
    comparison = _cross_validate(models, X_train, y_train, groups)
    best_name = comparison[0]["name"]
    best = models[best_name].fit(X_train, y_train)

    calibrated = CalibratedClassifierCV(FrozenEstimator(best), method="sigmoid").fit(X_cal, y_cal)
    probabilities = calibrated.predict_proba(X_test)[:, 1]
    predictions = (probabilities >= settings.DECISION_THRESHOLD).astype(int)

    tn, fp, fn, tp = confusion_matrix(y_test, predictions, labels=[0, 1]).ravel()
    fpr, tpr, _ = roc_curve(y_test, probabilities)
    importance = permutation_importance(calibrated, X_test, y_test, scoring="roc_auc", n_repeats=5, random_state=42, n_jobs=1)
    ranked = sorted(zip(ALL_FEATURES, importance.importances_mean), key=lambda item: -item[1])

    bands = {"medium_from": settings.RISK_MEDIUM_FROM, "high_from": settings.RISK_HIGH_FROM}
    band_rates = _band_outcomes(probabilities, y_test.to_numpy(), bands)

    version = f"churn-{now:%Y%m%d-%H%M}"
    metrics = {
        "model_version": version,
        "algorithm": best_name,
        "trained_at": now.isoformat() + "Z",
        "train_rows": int(len(X_train)),
        "calibration_rows": int(len(X_cal)),
        "test_rows": int(len(X_test)),
        "test_snapshot": test_date.date().isoformat(),
        "horizon_days": HORIZON,
        "test_churn_rate": round(float(y_test.mean()), 4),
        "threshold": settings.DECISION_THRESHOLD,
        "accuracy": round(float(accuracy_score(y_test, predictions)), 4),
        "precision": round(float(precision_score(y_test, predictions, zero_division=0)), 4),
        "recall": round(float(recall_score(y_test, predictions, zero_division=0)), 4),
        "f1": round(float(f1_score(y_test, predictions, zero_division=0)), 4),
        "roc_auc": round(float(roc_auc_score(y_test, probabilities)), 4),
        "pr_auc": round(float(average_precision_score(y_test, probabilities)), 4),
        "brier": round(float(brier_score_loss(y_test, probabilities)), 4),
        "confusion_matrix": {"tn": int(tn), "fp": int(fp), "fn": int(fn), "tp": int(tp)},
        "roc_curve": _downsample_curve(fpr, tpr),
        "feature_importance": [{"feature": f, "label": FEATURE_LABELS[f], "importance": round(float(v), 4)} for f, v in ranked[:12]],
        "candidates": comparison,
        "risk_bands": bands,
        "band_outcomes": band_rates,
    }

    # What a retained customer typically looks like; explanations compare against this.
    retained = X_train[y_train == 0]
    reference = {name: float(retained[name].median()) for name in NUMERIC_FEATURES}
    bundle = {"model": calibrated, "version": version, "features": ALL_FEATURES, "reference": reference,
              "explain_features": [f for f, value in ranked if f in NUMERIC_FEATURES and value > 0][:12] or NUMERIC_FEATURES[:12],
              "bands": bands}
    return bundle, metrics


def _band_outcomes(probabilities: np.ndarray, actual: np.ndarray, bands: dict) -> list[dict]:
    """Observed churn inside each risk band, which shows whether the bands mean anything."""
    medium, high = bands["medium_from"], bands["high_from"]
    masks = {"LOW": probabilities < medium, "MEDIUM": (probabilities >= medium) & (probabilities < high), "HIGH": probabilities >= high}
    return [{"band": band, "customers": int(mask.sum()), "observed_churn_rate": round(float(actual[mask].mean()), 4) if mask.any() else None}
            for band, mask in masks.items()]


def risk_level(probability: float, bands: dict) -> str:
    if probability >= bands["high_from"]:
        return "HIGH"
    if probability >= bands["medium_from"]:
        return "MEDIUM"
    return "LOW"
