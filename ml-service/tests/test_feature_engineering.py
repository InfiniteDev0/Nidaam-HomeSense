from datetime import timedelta

import pandas as pd

from ml.data_access import RawData
from ml.feature_engineering import ALL_FEATURES, active_population, build_features, churn_labels
from tests.conftest import days_ago


def test_one_row_per_customer_with_every_feature(raw, now):
    features = build_features(raw, now)
    assert sorted(features.index) == [1, 2, 3]
    assert list(features.columns) == ALL_FEATURES


def test_customers_not_yet_registered_are_excluded(raw, now):
    assert 3 not in build_features(raw, now - timedelta(days=10)).index


def test_future_events_cannot_change_past_features(raw):
    """The guard against target leakage: nothing after as_of may affect the features."""
    as_of = days_ago(100)
    before = build_features(raw, as_of)

    extra_session = pd.DataFrame({"user_id": [2], "session_id": ["future"], "start": [days_ago(1)], "views": [9], "cart_adds": [9], "purchases": [9], "searches": [9]})
    extra_order = pd.DataFrame({"order_id": [99], "user_id": [2], "placed_at": [days_ago(1)], "subtotal": [999.0], "discount_amount": [0.0], "total": [999.0], "promo_code": [None]})
    extra_review = pd.DataFrame({"user_id": [2], "rating": [5], "created_at": [days_ago(1)]})
    changed = RawData(customers=raw.customers, devices=raw.devices, order_items=raw.order_items,
                      orders=pd.concat([raw.orders, extra_order], ignore_index=True),
                      sessions=pd.concat([raw.sessions, extra_session], ignore_index=True),
                      reviews=pd.concat([raw.reviews, extra_review], ignore_index=True))
    pd.testing.assert_frame_equal(before, build_features(changed, as_of))


def test_recency_and_window_counts(raw, now):
    features = build_features(raw, now)
    assert round(features.loc[1, "days_since_last_session"]) == 10
    assert round(features.loc[1, "days_since_last_order"]) == 20
    assert features.loc[1, "sessions_30d"] == 1
    assert features.loc[1, "sessions_prev_30d"] == 1
    assert features.loc[1, "orders_90d"] == 1
    assert features.loc[1, "orders_prev_90d"] == 0
    assert features.loc[1, "devices_registered"] == 2
    assert features.loc[1, "category_diversity"] == 2


def test_never_ordered_recency_equals_tenure(raw, now):
    features = build_features(raw, now)
    assert features.loc[3, "orders_total"] == 0
    assert features.loc[3, "has_ordered"] == 0
    assert features.loc[3, "days_since_last_order"] == features.loc[3, "tenure_days"]
    assert features.loc[3, "top_category"] == "None"


def test_label_reflects_only_the_prediction_window(raw):
    labels = churn_labels(raw, days_ago(90), horizon_days=90)
    assert labels[1] == 0  # Visited and ordered inside the window.
    assert labels[2] == 1  # Nothing inside the window.


def test_active_population_excludes_long_lapsed_customers(raw, now):
    active = active_population(build_features(raw, now))
    assert active[1] and active[3]
    assert not active[2]


def test_implausible_age_becomes_missing(raw, now):
    raw.customers.loc[raw.customers["user_id"] == 1, "date_of_birth"] = pd.Timestamp("2024-01-01")
    assert pd.isna(build_features(raw, now).loc[1, "age"])
