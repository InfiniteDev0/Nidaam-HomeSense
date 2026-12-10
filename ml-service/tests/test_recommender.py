from datetime import datetime, timedelta

import numpy as np
import pandas as pd
import pytest

from ml.recommender import Config, HybridRecommender
from ml.train_recommender import _evaluate

NOW = datetime(2026, 6, 1)


@pytest.fixture
def products():
    return pd.DataFrame({
        "product_id": ["sofa1", "sofa2", "sofa3", "desk1", "desk2", "desk3"],
        "category": ["living-room"] * 3 + ["office"] * 3,
        "type": ["sofa"] * 3 + ["desk"] * 3,
        "style": ["Modern", "Modern", "Rustic", "Modern", "Rustic", "Rustic"],
        "material": ["Linen", "Linen", "Velvet", "Oak", "Oak", "Steel"],
        "tags": [["modern"], ["modern"], ["rustic"], ["solid-wood"], ["solid-wood"], ["metal"]],
        "price": [900, 1000, 1100, 300, 350, 400],
    })


@pytest.fixture
def interactions():
    """Two taste groups: sofa people and desk people."""
    rows = []
    for user in range(1, 21):
        items = ["sofa1", "sofa2"] if user <= 10 else ["desk1", "desk2"]
        for item in items:
            rows.append({"user_id": user, "product_id": item, "event_type": "PURCHASE", "ts": NOW - timedelta(days=user)})
    rows.append({"user_id": 30, "product_id": "sofa1", "event_type": "PRODUCT_VIEW", "ts": NOW - timedelta(days=2)})
    return pd.DataFrame(rows)


@pytest.fixture
def model(interactions, products):
    return HybridRecommender(Config(alpha=0.9, beta=0.0)).fit(interactions, products, NOW)


def history(model, item, event="PURCHASE"):
    return model.history_vector([{"productId": item, "eventType": event, "ts": NOW}], NOW)


def test_collaborative_signal_finds_co_purchased_item(model):
    results, source = model.recommend(history(model, "sofa1"), k=1, exclude={"sofa1"}, preferred_categories=[])
    assert source == "hybrid"
    assert results[0]["product_id"] == "sofa2"
    assert results[0]["because_product_id"] == "sofa1"


def test_excluded_items_never_appear(model):
    excluded = {"sofa1", "sofa2"}
    results, _ = model.recommend(history(model, "sofa1"), k=6, exclude=excluded, preferred_categories=[])
    assert excluded.isdisjoint({r["product_id"] for r in results})


def test_new_customer_falls_back_to_preferred_categories(model):
    empty = np.zeros(len(model.item_ids), dtype=np.float32)
    results, source = model.recommend(empty, k=3, exclude=set(), preferred_categories=["office"])
    assert source == "cold_start"
    assert all(r["product_id"].startswith("desk") for r in results)
    assert all(r["because_product_id"] is None for r in results)


def test_similar_items_prefer_same_type_and_exclude_self(model):
    results = model.similar("sofa1", recent=[], k=2, exclude=set())
    ids = [r["product_id"] for r in results]
    assert "sofa1" not in ids
    assert set(ids) == {"sofa2", "sofa3"}


def test_unknown_product_has_no_similar_items(model):
    assert model.similar("brand-new", recent=[], k=4, exclude=set()) == []


def test_unknown_products_in_history_are_ignored(model):
    vector = model.history_vector([{"productId": "gone", "eventType": "PURCHASE", "ts": NOW}], NOW)
    assert not vector.any()


def test_recent_activity_outweighs_old_activity(model):
    fresh = model.history_vector([{"productId": "sofa1", "eventType": "PRODUCT_VIEW", "ts": NOW}], NOW)
    old = model.history_vector([{"productId": "sofa1", "eventType": "PRODUCT_VIEW", "ts": NOW - timedelta(days=360)}], NOW)
    assert fresh[model.index["sofa1"]] > old[model.index["sofa1"]]


def test_precision_at_k_is_computed_correctly(model, interactions):
    past = pd.DataFrame([{"user_id": 1, "product_id": "sofa1", "event_type": "PRODUCT_VIEW", "ts": NOW}])
    future = pd.DataFrame([{"user_id": 1, "product_id": "sofa2", "event_type": "PURCHASE", "ts": NOW}])
    result = _evaluate(model, past, future, NOW, k=2, mode="knn")
    assert result["users"] == 1
    assert result["precision"] == 0.5
    assert result["recall"] == 1.0
    assert result["hit_rate"] == 1.0
