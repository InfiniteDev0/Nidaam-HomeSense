"""Turn raw database rows into consistent, typed frames."""
from __future__ import annotations

import pandas as pd

from .data_access import RawData

VALID_GENDERS = {"Female", "Male"}
VALID_MARITAL = {"Married", "Single", "Divorced"}
UNKNOWN = "Unknown"


def _normalise_category(series: pd.Series, allowed: set[str]) -> pd.Series:
    cleaned = series.astype("string").str.strip().str.title()
    return cleaned.where(cleaned.isin(allowed), UNKNOWN).fillna(UNKNOWN).astype(str)


def clean_customers(frame: pd.DataFrame) -> pd.DataFrame:
    out = frame.drop_duplicates("user_id").copy()
    out["registered_at"] = pd.to_datetime(out["registered_at"], errors="coerce")
    out = out.dropna(subset=["registered_at"])
    out["date_of_birth"] = pd.to_datetime(out["date_of_birth"], errors="coerce")
    out["gender"] = _normalise_category(out["gender"], VALID_GENDERS)
    out["marital_status"] = _normalise_category(out["marital_status"], VALID_MARITAL)
    city = out["city"].astype("string").str.strip().str.title()
    out["city"] = city.mask(city.eq("")).fillna(UNKNOWN).astype(str)
    out["n_preferred_categories"] = pd.to_numeric(out["n_preferred_categories"], errors="coerce").fillna(0).astype(int)
    return out.reset_index(drop=True)


def clean_orders(frame: pd.DataFrame) -> pd.DataFrame:
    out = frame.drop_duplicates("order_id").copy()
    out["placed_at"] = pd.to_datetime(out["placed_at"], errors="coerce")
    for column in ("subtotal", "discount_amount", "total"):
        out[column] = pd.to_numeric(out[column], errors="coerce")
    out = out.dropna(subset=["placed_at", "total"])
    out = out[out["total"] > 0]
    out["discount_amount"] = out["discount_amount"].fillna(0).clip(lower=0)
    return out.reset_index(drop=True)


def clean_sessions(frame: pd.DataFrame) -> pd.DataFrame:
    out = frame.drop_duplicates(["user_id", "session_id"]).copy()
    # MongoDB returns timezone-naive UTC datetimes.
    out["start"] = pd.to_datetime(out["start"], errors="coerce")
    out = out.dropna(subset=["user_id", "start"])
    out["user_id"] = out["user_id"].astype(int)
    for column in ("views", "cart_adds", "purchases", "searches"):
        out[column] = pd.to_numeric(out[column], errors="coerce").fillna(0).clip(lower=0).astype(int)
    return out.reset_index(drop=True)


def clean_reviews(frame: pd.DataFrame) -> pd.DataFrame:
    out = frame.copy()
    out["created_at"] = pd.to_datetime(out["created_at"], errors="coerce")
    out["rating"] = pd.to_numeric(out["rating"], errors="coerce")
    out = out.dropna(subset=["created_at", "rating"])
    out = out[out["rating"].between(1, 5)]
    out["user_id"] = out["user_id"].astype(int)
    return out.reset_index(drop=True)


def clean_raw(raw: RawData) -> RawData:
    devices = raw.devices.copy()
    devices["first_seen_at"] = pd.to_datetime(devices["first_seen_at"], errors="coerce")
    items = raw.order_items.copy()
    items["placed_at"] = pd.to_datetime(items["placed_at"], errors="coerce")
    return RawData(customers=clean_customers(raw.customers), devices=devices.dropna(subset=["first_seen_at"]),
                   orders=clean_orders(raw.orders), order_items=items.dropna(subset=["placed_at"]),
                   sessions=clean_sessions(raw.sessions), reviews=clean_reviews(raw.reviews))
