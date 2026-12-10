"""Shared fixtures. These tests need no database: all inputs are built in memory."""
from __future__ import annotations

import sys
from datetime import datetime, timedelta
from pathlib import Path

import pandas as pd
import pytest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from ml.data_access import RawData  # noqa: E402

NOW = datetime(2026, 6, 1, 12, 0)


def days_ago(days: float) -> datetime:
    return NOW - timedelta(days=days)


@pytest.fixture
def now() -> datetime:
    return NOW


@pytest.fixture
def raw() -> RawData:
    """Customer 1 stays active, customer 2 fades out, customer 3 has just joined."""
    customers = pd.DataFrame({
        "user_id": [1, 2, 3],
        "registered_at": [days_ago(400), days_ago(300), days_ago(5)],
        "gender": ["Female", "Male", "Unknown"],
        "date_of_birth": [pd.Timestamp("1990-01-01"), pd.Timestamp("1985-06-15"), pd.NaT],
        "marital_status": ["Married", "Single", "Unknown"],
        "city": ["Hargeisa", "Mogadishu", "Unknown"],
        "n_preferred_categories": [2, 0, 1],
    })
    devices = pd.DataFrame({"user_id": [1, 1, 2], "first_seen_at": [days_ago(390), days_ago(50), days_ago(290)]})
    orders = pd.DataFrame({
        "order_id": [10, 11, 12],
        "user_id": [1, 1, 2],
        "placed_at": [days_ago(200), days_ago(20), days_ago(170)],
        "subtotal": [500.0, 300.0, 200.0],
        "discount_amount": [50.0, 0.0, 0.0],
        "total": [450.0, 300.0, 200.0],
        "promo_code": ["WELCOME10", None, None],
    })
    order_items = pd.DataFrame({
        "user_id": [1, 1, 2],
        "placed_at": [days_ago(200), days_ago(20), days_ago(170)],
        "category": ["bedroom", "dining", "office"],
        "quantity": [1, 2, 1],
    })
    sessions = pd.DataFrame({
        "user_id": [1, 1, 1, 2],
        "session_id": ["a", "b", "c", "d"],
        "start": [days_ago(200), days_ago(45), days_ago(10), days_ago(170)],
        "views": [3, 2, 4, 1],
        "cart_adds": [1, 0, 2, 1],
        "purchases": [1, 0, 1, 1],
        "searches": [0, 1, 0, 0],
    })
    reviews = pd.DataFrame({"user_id": [1, 2], "rating": [5, 1], "created_at": [days_ago(180), days_ago(160)]})
    return RawData(customers=customers, devices=devices, orders=orders, order_items=order_items, sessions=sessions, reviews=reviews)
