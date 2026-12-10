"""The internal API must reject anything that is not correctly signed by the web server."""
import time

import pytest
from fastapi.testclient import TestClient

from app import main
from app.model_store import LoadedModels, store
from app.schemas import ChurnPrediction, ChurnResponse
from app.security import sign
from ml import settings

SECRET = "test-secret"
BODY = b'{"customer_ids":[1]}'


class FakeInference:
    @staticmethod
    def predict_churn(models, customer_ids):
        return ChurnResponse(model_version="v1", predictions=[ChurnPrediction(customer_id=customer_ids[0], probability=0.7, risk_level="HIGH", top_factors=[])])


@pytest.fixture
def client(monkeypatch):
    monkeypatch.setattr(settings, "SERVICE_SECRET", SECRET)
    monkeypatch.setattr(main, "inference", FakeInference)
    monkeypatch.setattr(store, "_models", LoadedModels(churn={"version": "c"}, recommender={"version": "r"}, metrics={}))
    monkeypatch.setattr(store, "load", lambda: True)
    return TestClient(main.app)


def headers(timestamp=None, secret=SECRET, path="/predict-churn", body=BODY):
    stamp = str(int(time.time()) if timestamp is None else timestamp)
    return {"X-Nidaam-Timestamp": stamp, "X-Nidaam-Signature": sign(secret, stamp, "POST", path, body), "Content-Type": "application/json"}


def test_known_signature_matches_java_implementation():
    """The same vector is asserted in HmacSigningInterceptorTest, so both sides must agree."""
    actual = sign("shared-secret", "1700000000", "POST", "/predict-churn", b'{"customer_ids":[1,2]}')
    assert actual == "7cff3e405a41e8dc385f2864c87c626f47504da424a28cf0ce2faad7daa562bb"


def test_valid_signature_is_accepted(client):
    response = client.post("/predict-churn", content=BODY, headers=headers())
    assert response.status_code == 200
    assert response.json()["predictions"][0]["risk_level"] == "HIGH"


def test_missing_signature_is_rejected(client):
    assert client.post("/predict-churn", content=BODY, headers={"Content-Type": "application/json"}).status_code == 401


def test_wrong_secret_is_rejected(client):
    assert client.post("/predict-churn", content=BODY, headers=headers(secret="wrong")).status_code == 401


def test_tampered_body_is_rejected(client):
    assert client.post("/predict-churn", content=b'{"customer_ids":[2]}', headers=headers()).status_code == 401


def test_signature_for_another_path_is_rejected(client):
    assert client.post("/predict-churn", content=BODY, headers=headers(path="/retrain")).status_code == 401


def test_expired_timestamp_is_rejected(client):
    old = int(time.time()) - settings.SIGNATURE_MAX_AGE_SECONDS - 5
    assert client.post("/predict-churn", content=BODY, headers=headers(timestamp=old)).status_code == 401


def test_invalid_payload_is_rejected_after_authentication(client):
    body = b'{"customer_ids":[]}'
    assert client.post("/predict-churn", content=body, headers=headers(body=body)).status_code == 422


def test_health_is_public_and_reveals_no_data(client):
    response = client.get("/health")
    assert response.status_code == 200
    assert set(response.json()) == {"status", "models_loaded", "uptime_seconds", "churn_model", "recommender"}


def test_interactive_docs_are_disabled(client):
    assert client.get("/docs").status_code == 404
    assert client.get("/openapi.json").status_code == 404
