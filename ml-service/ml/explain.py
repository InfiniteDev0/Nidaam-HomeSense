"""Per-customer reasons behind a churn score.

For each customer, a key feature is reset to the typical value of a retained
customer and the model re-scored. The features whose reset lowers risk the most
are that customer's reasons, which works with any model family.
"""
from __future__ import annotations

from typing import Callable

import numpy as np
import pandas as pd

MAX_REASONS = 3
MIN_IMPACT = 0.01
# When a customer has not visited at all, these only restate that fact.
IMPLIED_BY_ABSENCE = {"sessions_30d", "sessions_90d", "sessions_prev_30d", "session_trend", "views_30d", "cart_adds_30d", "searches_30d"}


def _count(value: float, noun: str, plural: str | None = None) -> str:
    """'1 visit', '3 visits'."""
    n = int(round(value))
    return f"{n} {noun if n == 1 else plural or noun + 's'}"


_REASONS: dict[str, Callable[[float], str]] = {
    "days_since_last_session": lambda v: f"No visit for {_count(v, 'day')}",
    "days_since_last_order": lambda v: f"No order for {_count(v, 'day')}",
    "sessions_30d": lambda v: f"{_count(v, 'visit')} in the last 30 days",
    "sessions_90d": lambda v: f"{_count(v, 'visit')} in the last 90 days",
    "sessions_prev_30d": lambda v: f"{_count(v, 'visit')} in the prior 30 days",
    "session_trend": lambda v: f"Visits changed by {int(v):+d} against the prior 30 days",
    "orders_90d": lambda v: f"{_count(v, 'order')} in the last 90 days",
    "orders_prev_90d": lambda v: f"{_count(v, 'order')} in the prior 90 days",
    "orders_total": lambda v: f"{_count(v, 'lifetime order')}",
    "views_30d": lambda v: f"{_count(v, 'product view')} in the last 30 days",
    "cart_adds_30d": lambda v: f"{_count(v, 'cart addition')} in the last 30 days",
    "cart_abandon_rate_90d": lambda v: f"Abandoned {v * 100:.0f}% of cart items",
    "devices_registered": lambda v: _count(v, "registered device"),
    "tenure_days": lambda v: f"Customer for {_count(v, 'day')}",
    "avg_rating_given": lambda v: f"Average review score of {v:.1f}",
    "low_ratings_count": lambda v: _count(v, "low product rating"),
    "spend_90d": lambda v: f"${v:,.0f} spent in the last 90 days",
    "searches_30d": lambda v: f"{_count(v, 'search', 'searches')} in the last 30 days",
    "avg_order_value": lambda v: f"${v:,.0f} average order value",
    "spend_total": lambda v: f"${v:,.0f} lifetime spend",
}


def explain_batch(model, features: pd.DataFrame, reference: dict[str, float], probabilities: np.ndarray,
                  candidates: list[str]) -> list[list[dict]]:
    """Return up to three reasons per row, largest impact first."""
    usable = [c for c in candidates if c in _REASONS and c in reference]
    impacts = np.zeros((len(features), len(usable)))
    for position, feature in enumerate(usable):
        altered = features.copy()
        altered[feature] = reference[feature]
        impacts[:, position] = probabilities - model.predict_proba(altered)[:, 1]

    results: list[list[dict]] = []
    for row in range(len(features)):
        reasons: list[dict] = []
        record = features.iloc[row]
        has_recent_visit = float(record["sessions_30d"]) > 0
        for position in np.argsort(-impacts[row]):
            impact = float(impacts[row, position])
            if impact < MIN_IMPACT or len(reasons) == MAX_REASONS:
                break
            feature = usable[position]
            value = record[feature]
            if pd.isna(value) or (feature in IMPLIED_BY_ABSENCE and not has_recent_visit):
                continue
            reasons.append({"label": _REASONS[feature](float(value)), "impact": round(impact, 3)})
        results.append(reasons)
    return results
