"""Online prediction logic that sits behind the REST endpoints."""
from __future__ import annotations

import time
from datetime import datetime, timezone

from ml.data_access import load_raw, recent_user_events
from ml.data_cleaning import clean_raw
from ml.explain import explain_batch
from ml.feature_engineering import build_features
from ml.train_churn import risk_level

from .model_store import LoadedModels
from .schemas import ChurnPrediction, ChurnResponse, Factor, RecommendationRequest, RecommendationResponse, RecommendedItem, SimilarRequest, SimilarResponse


def _utc_now() -> datetime:
    return datetime.now(timezone.utc).replace(tzinfo=None)


def predict_churn(models: LoadedModels, customer_ids: list[int]) -> ChurnResponse:
    bundle = models.churn
    # The same cleaning and feature code as training, so scores match what was evaluated.
    features = build_features(clean_raw(load_raw(customer_ids)), _utc_now())
    if features.empty:
        return ChurnResponse(model_version=bundle["version"], predictions=[])

    probabilities = bundle["model"].predict_proba(features)[:, 1]
    reasons = explain_batch(bundle["model"], features, bundle["reference"], probabilities, bundle["explain_features"])
    predictions = [
        ChurnPrediction(customer_id=int(customer), probability=round(float(probability), 5),
                        risk_level=risk_level(float(probability), bundle["bands"]),
                        days_inactive=int(inactive),
                        top_factors=[Factor(**reason) for reason in reason_list])
        for customer, probability, inactive, reason_list in zip(features.index, probabilities, features["days_since_last_session"], reasons)
    ]
    return ChurnResponse(model_version=bundle["version"], predictions=predictions)


def recommend(models: LoadedModels, request: RecommendationRequest) -> RecommendationResponse:
    started = time.perf_counter()
    model = models.recommender["model"]
    events = recent_user_events(request.user_id)
    history = model.history_vector(events, _utc_now())
    # Furniture is rarely bought twice, so purchased items do not come back.
    purchased = {event["productId"] for event in events if event["eventType"] == "PURCHASE"}
    items, source = model.recommend(history, request.k, purchased | set(request.exclude_product_ids), request.preferred_categories)
    return RecommendationResponse(model_version=models.recommender["version"], source=source,
                                  latency_ms=round((time.perf_counter() - started) * 1000, 2),
                                  items=[RecommendedItem(**item) for item in items])


def similar(models: LoadedModels, request: SimilarRequest) -> SimilarResponse:
    started = time.perf_counter()
    model = models.recommender["model"]
    items = model.similar(request.product_id, request.recent_product_ids, request.k, set(request.exclude_product_ids))
    return SimilarResponse(model_version=models.recommender["version"], latency_ms=round((time.perf_counter() - started) * 1000, 2),
                           items=[RecommendedItem(**item) for item in items])
