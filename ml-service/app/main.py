"""Internal ML API. Only the Spring Boot server calls it; every route but /health is signed."""
from __future__ import annotations

import json
import time
from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI, HTTPException, status

from ml import settings

from . import inference
from .model_store import LoadedModels, store
from .retraining import job
from .schemas import ChurnRequest, ChurnResponse, RecommendationRequest, RecommendationResponse, RetrainStatus, SimilarRequest, SimilarResponse
from .security import verify_signature

started_at = time.time()


@asynccontextmanager
async def lifespan(_: FastAPI):
    store.load()
    yield


# Interactive docs are off: this API has no public audience.
app = FastAPI(title="Nidaam HomeSense ML Service", lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)
signed = [Depends(verify_signature)]


def require_models() -> LoadedModels:
    models = store.current
    if models is None:
        raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, "Models are not loaded. Run the training pipeline.")
    return models


@app.get("/health")
def health() -> dict:
    models = store.current
    return {
        "status": "ok" if models else "degraded",
        "models_loaded": models is not None,
        "uptime_seconds": int(time.time() - started_at),
        "churn_model": models.churn["version"] if models else None,
        "recommender": models.recommender["version"] if models else None,
    }


@app.post("/predict-churn", response_model=ChurnResponse, dependencies=signed)
def predict_churn(request: ChurnRequest, models: LoadedModels = Depends(require_models)) -> ChurnResponse:
    return inference.predict_churn(models, request.customer_ids)


@app.post("/get-recommendations", response_model=RecommendationResponse, dependencies=signed)
def get_recommendations(request: RecommendationRequest, models: LoadedModels = Depends(require_models)) -> RecommendationResponse:
    return inference.recommend(models, request)


@app.post("/similar-items", response_model=SimilarResponse, dependencies=signed)
def similar_items(request: SimilarRequest, models: LoadedModels = Depends(require_models)) -> SimilarResponse:
    return inference.similar(models, request)


@app.get("/model-metrics", dependencies=signed)
def model_metrics(models: LoadedModels = Depends(require_models)) -> dict:
    history = []
    if settings.HISTORY_PATH.exists():
        lines = settings.HISTORY_PATH.read_text(encoding="utf-8").splitlines()
        history = [json.loads(line) for line in reversed(lines[-20:]) if line.strip()]
    return {**models.metrics, "history": history}


@app.post("/retrain", status_code=status.HTTP_202_ACCEPTED, response_model=RetrainStatus, dependencies=signed)
def retrain() -> RetrainStatus:
    if not job.start():
        raise HTTPException(status.HTTP_409_CONFLICT, "A retraining job is already running")
    return job.status


@app.get("/retrain/status", response_model=RetrainStatus, dependencies=signed)
def retrain_status() -> RetrainStatus:
    return job.status
