"""Churn features, computed point-in-time.

`build_features` is the only feature implementation. Training and live scoring both
call it, so the two can never disagree. Everything it uses is filtered to events at
or before `as_of`, which prevents future information leaking into training.
"""
from __future__ import annotations

from datetime import datetime, timedelta

import numpy as np
import pandas as pd

from . import settings
from .data_access import RawData

NUMERIC_FEATURES = [
    "age", "tenure_days", "devices_registered", "n_preferred_categories",
    "orders_total", "orders_90d", "orders_prev_90d", "spend_total", "spend_90d", "avg_order_value",
    "days_since_last_order", "has_ordered", "promo_order_share", "discount_rate", "category_diversity",
    "sessions_30d", "sessions_prev_30d", "sessions_90d", "session_trend", "days_since_last_session",
    "views_30d", "cart_adds_30d", "cart_abandon_rate_90d", "searches_30d",
    "reviews_count", "avg_rating_given", "low_ratings_count",
]
CATEGORICAL_FEATURES = ["gender", "marital_status", "city", "top_category"]
ALL_FEATURES = NUMERIC_FEATURES + CATEGORICAL_FEATURES

FEATURE_LABELS = {
    "age": "Age", "tenure_days": "Tenure", "devices_registered": "Devices registered",
    "n_preferred_categories": "Preferred categories", "orders_total": "Lifetime orders",
    "orders_90d": "Orders, last 90 days", "orders_prev_90d": "Orders, prior 90 days",
    "spend_total": "Lifetime spend", "spend_90d": "Spend, last 90 days", "avg_order_value": "Average order value",
    "days_since_last_order": "Days since last order", "has_ordered": "Has ever ordered",
    "promo_order_share": "Share of orders with a promo", "discount_rate": "Average discount rate",
    "category_diversity": "Categories purchased", "sessions_30d": "Visits, last 30 days",
    "sessions_prev_30d": "Visits, prior 30 days", "sessions_90d": "Visits, last 90 days",
    "session_trend": "Change in visits", "days_since_last_session": "Days since last visit",
    "views_30d": "Product views, last 30 days", "cart_adds_30d": "Cart additions, last 30 days",
    "cart_abandon_rate_90d": "Cart abandonment rate", "searches_30d": "Searches, last 30 days",
    "reviews_count": "Reviews written", "avg_rating_given": "Average rating given",
    "low_ratings_count": "Low ratings given", "gender": "Gender", "marital_status": "Marital status",
    "city": "City", "top_category": "Top purchased category",
}


def _between(frame: pd.DataFrame, column: str, as_of: datetime, newer_than_days: int, older_than_days: int = 0) -> pd.DataFrame:
    """Rows dated in (as_of - newer_than_days, as_of - older_than_days]."""
    high = as_of - timedelta(days=older_than_days)
    low = as_of - timedelta(days=newer_than_days)
    return frame[(frame[column] > low) & (frame[column] <= high)]


def build_features(raw: RawData, as_of: datetime) -> pd.DataFrame:
    """One row per customer registered by `as_of`, indexed by user_id."""
    customers = raw.customers[raw.customers["registered_at"] <= as_of].set_index("user_id")
    features = pd.DataFrame(index=customers.index)

    age = (as_of - customers["date_of_birth"]).dt.days / 365.25
    features["age"] = age.where(age.between(16, 100))
    features["tenure_days"] = (as_of - customers["registered_at"]).dt.total_seconds() / 86400
    features["gender"] = customers["gender"]
    features["marital_status"] = customers["marital_status"]
    features["city"] = customers["city"]
    features["n_preferred_categories"] = customers["n_preferred_categories"]

    devices = raw.devices[raw.devices["first_seen_at"] <= as_of]
    features["devices_registered"] = devices.groupby("user_id").size()

    _add_order_features(features, raw, as_of)
    _add_session_features(features, raw, as_of)
    _add_review_features(features, raw, as_of)

    fill_zero = ["devices_registered", "orders_total", "orders_90d", "orders_prev_90d", "spend_total", "spend_90d",
                 "avg_order_value", "promo_order_share", "discount_rate", "category_diversity",
                 "sessions_30d", "sessions_prev_30d", "sessions_90d", "views_30d", "cart_adds_30d",
                 "cart_abandon_rate_90d", "searches_30d", "reviews_count", "low_ratings_count"]
    features[fill_zero] = features[fill_zero].fillna(0)
    features["has_ordered"] = (features["orders_total"] > 0).astype(int)
    features["session_trend"] = features["sessions_30d"] - features["sessions_prev_30d"]
    # "Never" is at least as long as the whole time the customer has been registered.
    for column in ("days_since_last_order", "days_since_last_session"):
        features[column] = features[column].fillna(features["tenure_days"])
    features["top_category"] = features["top_category"].fillna("None")
    return features[ALL_FEATURES]


def _add_order_features(features: pd.DataFrame, raw: RawData, as_of: datetime) -> None:
    orders = raw.orders[raw.orders["placed_at"] <= as_of]
    grouped = orders.groupby("user_id")
    features["orders_total"] = grouped.size()
    features["spend_total"] = grouped["total"].sum()
    features["avg_order_value"] = grouped["total"].mean()
    features["days_since_last_order"] = (as_of - grouped["placed_at"].max()).dt.total_seconds() / 86400
    features["promo_order_share"] = grouped["promo_code"].agg(lambda s: s.notna().mean())
    features["discount_rate"] = grouped["discount_amount"].sum() / grouped["subtotal"].sum().replace(0, np.nan)

    recent = _between(orders, "placed_at", as_of, 90).groupby("user_id")
    features["orders_90d"] = recent.size()
    features["spend_90d"] = recent["total"].sum()
    features["orders_prev_90d"] = _between(orders, "placed_at", as_of, 180, 90).groupby("user_id").size()

    items = raw.order_items[raw.order_items["placed_at"] <= as_of]
    features["category_diversity"] = items.groupby("user_id")["category"].nunique()
    if len(items):
        totals = items.groupby(["user_id", "category"])["quantity"].sum().reset_index()
        top = totals.sort_values(["user_id", "quantity", "category"], ascending=[True, False, True]).drop_duplicates("user_id")
        features["top_category"] = top.set_index("user_id")["category"]
    else:
        features["top_category"] = np.nan


def _add_session_features(features: pd.DataFrame, raw: RawData, as_of: datetime) -> None:
    sessions = raw.sessions[raw.sessions["start"] <= as_of]
    features["days_since_last_session"] = (as_of - sessions.groupby("user_id")["start"].max()).dt.total_seconds() / 86400

    last_30 = _between(sessions, "start", as_of, 30).groupby("user_id")
    features["sessions_30d"] = last_30.size()
    features["views_30d"] = last_30["views"].sum()
    features["cart_adds_30d"] = last_30["cart_adds"].sum()
    features["searches_30d"] = last_30["searches"].sum()
    features["sessions_prev_30d"] = _between(sessions, "start", as_of, 60, 30).groupby("user_id").size()

    last_90 = _between(sessions, "start", as_of, 90).groupby("user_id")
    features["sessions_90d"] = last_90.size()
    adds = last_90["cart_adds"].sum()
    purchases = last_90["purchases"].sum()
    features["cart_abandon_rate_90d"] = (1 - (purchases / adds.replace(0, np.nan))).clip(0, 1)


def _add_review_features(features: pd.DataFrame, raw: RawData, as_of: datetime) -> None:
    reviews = raw.reviews[raw.reviews["created_at"] <= as_of]
    grouped = reviews.groupby("user_id")["rating"]
    features["reviews_count"] = grouped.size()
    features["avg_rating_given"] = grouped.mean()
    features["low_ratings_count"] = reviews[reviews["rating"] <= 2].groupby("user_id").size()


def churn_labels(raw: RawData, as_of: datetime, horizon_days: int = settings.CHURN_HORIZON_DAYS) -> pd.Series:
    """1 if a customer neither orders nor visits in the `horizon_days` after `as_of`."""
    end = as_of + timedelta(days=horizon_days)
    customers = raw.customers.loc[raw.customers["registered_at"] <= as_of, "user_id"]
    ordered = raw.orders[(raw.orders["placed_at"] > as_of) & (raw.orders["placed_at"] <= end)]["user_id"]
    visited = raw.sessions[(raw.sessions["start"] > as_of) & (raw.sessions["start"] <= end)]["user_id"]
    retained = set(ordered) | set(visited)
    return pd.Series([0 if user in retained else 1 for user in customers], index=customers.values, name="churned")


def active_population(features: pd.DataFrame) -> pd.Series:
    """Customers who can still churn: seen in the last 90 days, or newly registered.

    Long-lapsed customers are left out of training and evaluation. They almost never
    return, so including them would make the model look far better than it is.
    """
    return (features["days_since_last_session"] <= settings.CHURN_HORIZON_DAYS) | (features["tenure_days"] <= settings.CHURN_HORIZON_DAYS)
