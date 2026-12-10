"""Request and response contracts for the internal REST API."""
from __future__ import annotations

from pydantic import BaseModel, Field


class ChurnRequest(BaseModel):
    customer_ids: list[int] = Field(min_length=1, max_length=1000)


class Factor(BaseModel):
    label: str
    impact: float


class ChurnPrediction(BaseModel):
    customer_id: int
    probability: float
    risk_level: str
    days_inactive: int = 0
    top_factors: list[Factor]


class ChurnResponse(BaseModel):
    model_version: str
    predictions: list[ChurnPrediction]


class RecommendationRequest(BaseModel):
    user_id: int
    k: int = Field(default=12, ge=1, le=50)
    exclude_product_ids: list[str] = Field(default_factory=list, max_length=200)
    preferred_categories: list[str] = Field(default_factory=list, max_length=20)


class RecommendedItem(BaseModel):
    product_id: str
    score: float
    because_product_id: str | None = None


class RecommendationResponse(BaseModel):
    model_version: str
    source: str
    latency_ms: float
    items: list[RecommendedItem]


class SimilarRequest(BaseModel):
    product_id: str
    recent_product_ids: list[str] = Field(default_factory=list, max_length=20)
    exclude_product_ids: list[str] = Field(default_factory=list, max_length=200)
    k: int = Field(default=8, ge=1, le=50)


class SimilarResponse(BaseModel):
    model_version: str
    latency_ms: float
    items: list[RecommendedItem]


class RetrainStatus(BaseModel):
    state: str
    started_at: str | None = None
    finished_at: str | None = None
    error: str | None = None
