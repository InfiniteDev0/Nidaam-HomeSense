"""Select, evaluate and fit the recommender using time-based holdouts.

Timeline, relative to `now`:
    ... history ... | validation window (tunes settings) | test window (reports metrics) |

Each window asks: given what a shopper had done before it, did the top-K list contain
what they later added to cart or bought? A popularity baseline gives the numbers context.
"""
from __future__ import annotations

from datetime import datetime, timedelta

import numpy as np
import pandas as pd

from . import settings
from .recommender import Config, HybridRecommender

VALIDATION_DAYS = 45
TEST_DAYS = 45
RELEVANT_EVENTS = ("ADD_TO_CART", "PURCHASE")
ALPHAS = (0.3, 0.5, 0.7, 0.9)
BETAS = (0.0, 0.05, 0.15)
GAMMAS = (0.0, 0.25, 0.5, 1.0)


def _evaluate(model: HybridRecommender, history: pd.DataFrame, future: pd.DataFrame, reference_time: datetime, k: int,
              mode: str = "hybrid", config: Config | None = None) -> dict:
    relevant_events = future[future["event_type"].isin(RELEVANT_EVENTS) & future["product_id"].isin(model.index)]
    relevant_by_user = relevant_events.groupby("user_id")["product_id"].agg(set)
    history_by_user = dict(tuple(history[history["user_id"].isin(relevant_by_user.index)].groupby("user_id")))
    catalogue_seen: set[str] = set()
    precisions, recalls, hits, ndcgs = [], [], [], []

    for user, relevant in relevant_by_user.items():
        past = history_by_user.get(user)
        if past is None:
            continue
        purchased = set(past.loc[past["event_type"] == "PURCHASE", "product_id"])
        targets = relevant - purchased
        if not targets:
            continue
        scores = model.score(model.history_vector(past, reference_time), mode=mode, config=config).astype(np.float64)
        for item in purchased:
            if item in model.index:
                scores[model.index[item]] = -np.inf
        top = [model.item_ids[i] for i in np.argsort(-scores)[:k]]
        catalogue_seen.update(top)
        gains = [1 if item in targets else 0 for item in top]
        found = sum(gains)
        precisions.append(found / k)
        recalls.append(found / len(targets))
        hits.append(1 if found else 0)
        dcg = sum(g / np.log2(rank + 2) for rank, g in enumerate(gains))
        ideal = sum(1 / np.log2(rank + 2) for rank in range(min(k, len(targets))))
        ndcgs.append(dcg / ideal)

    if not precisions:
        return {"users": 0, "precision": 0.0, "recall": 0.0, "hit_rate": 0.0, "ndcg": 0.0, "coverage": 0.0}
    return {"users": len(precisions), "precision": float(np.mean(precisions)), "recall": float(np.mean(recalls)),
            "hit_rate": float(np.mean(hits)), "ndcg": float(np.mean(ndcgs)), "coverage": len(catalogue_seen) / len(model.item_ids)}


def train(interactions: pd.DataFrame, products: pd.DataFrame, now: datetime) -> tuple[HybridRecommender, dict]:
    k = settings.RECOMMENDATION_K
    frame = interactions.copy()
    frame["ts"] = pd.to_datetime(frame["ts"])
    test_start = now - timedelta(days=TEST_DAYS)
    validation_start = test_start - timedelta(days=VALIDATION_DAYS)

    # 1. Choose settings on the validation window.
    history = frame[frame["ts"] <= validation_start]
    validation = frame[(frame["ts"] > validation_start) & (frame["ts"] <= test_start)]
    tuner = HybridRecommender().fit(history, products, validation_start)
    best_config, best_precision = Config(), -1.0
    for cf_method in ("knn", "svd"):
        for alpha in ALPHAS:
            for beta, gamma in ((b, g) for b in BETAS for g in GAMMAS):
                config = Config(cf_method=cf_method, alpha=alpha, beta=beta, gamma=gamma)
                result = _evaluate(tuner, history, validation, validation_start, k, config=config)
                if result["precision"] > best_precision:
                    best_config, best_precision = config, result["precision"]

    # 2. Measure every approach on the untouched test window.
    history = frame[frame["ts"] <= test_start]
    test = frame[frame["ts"] > test_start]
    evaluated = HybridRecommender(best_config).fit(history, products, test_start)
    names = {"popularity": "Popularity baseline", "content": "Content-based (TF-IDF)", "knn": "Item-KNN collaborative",
             "svd": "SVD collaborative", "hybrid": "Hybrid (deployed)"}
    results = {mode: _evaluate(evaluated, history, test, test_start, k, mode=mode) for mode in names}
    deployed, baseline = results["hybrid"], results["popularity"]

    # 3. Refit on everything so live similarities include the newest behaviour.
    final = HybridRecommender(best_config).fit(frame, products, now)
    version = f"reco-{now:%Y%m%d-%H%M}"
    metrics = {
        "model_version": version,
        "algorithm": f"Hybrid: {'SVD' if best_config.cf_method == 'svd' else 'Item-KNN'} CF + TF-IDF content + popularity + viewed items",
        "trained_at": now.isoformat() + "Z",
        "k": k,
        "config": {"cf_method": best_config.cf_method, "alpha": best_config.alpha, "beta": best_config.beta, "gamma": best_config.gamma},
        "n_items": len(final.item_ids),
        "n_users": int(frame["user_id"].nunique()),
        "n_interactions": int(len(frame)),
        "test_days": TEST_DAYS,
        "users_evaluated": deployed["users"],
        "precision_at_k": round(deployed["precision"], 4),
        "recall_at_k": round(deployed["recall"], 4),
        "hit_rate_at_k": round(deployed["hit_rate"], 4),
        "ndcg_at_k": round(deployed["ndcg"], 4),
        "catalog_coverage": round(deployed["coverage"], 4),
        "baseline_precision_at_k": round(baseline["precision"], 4),
        "lift_over_popularity": round(deployed["precision"] / baseline["precision"], 2) if baseline["precision"] else None,
        "candidates": [{"name": label, "precision_at_k": round(results[mode]["precision"], 4), "recall_at_k": round(results[mode]["recall"], 4),
                        "hit_rate_at_k": round(results[mode]["hit_rate"], 4), "ndcg_at_k": round(results[mode]["ndcg"], 4)}
                       for mode, label in names.items()],
    }
    return final, {**metrics, "_version": version}
