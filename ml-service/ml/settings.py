"""Configuration shared by the training pipeline and the API.

Values come from the environment, then from the project's .env file.
"""
from __future__ import annotations

import os
from pathlib import Path

from dotenv import load_dotenv

PROJECT_ROOT = Path(__file__).resolve().parents[2]
load_dotenv(PROJECT_ROOT / ".env", override=False)

MYSQL_HOST = os.getenv("MYSQL_HOST", "127.0.0.1")
MYSQL_PORT = int(os.getenv("MYSQL_PORT", "3306"))
MYSQL_DATABASE = os.getenv("MYSQL_DATABASE", "nidaam_homesense")
MYSQL_USER = os.getenv("MYSQL_ML_USER", "nidaam_ml")
MYSQL_PASSWORD = os.getenv("MYSQL_ML_PASSWORD", "")

MONGODB_URI = os.getenv("MONGODB_URI", "mongodb://127.0.0.1:27017")
MONGODB_DATABASE = os.getenv("MONGODB_DATABASE", "nidaam_homesense")

SERVICE_SECRET = os.getenv("ML_SERVICE_SECRET", "")
SIGNATURE_MAX_AGE_SECONDS = 60

MODEL_DIR = Path(os.getenv("ML_MODEL_DIR", str(PROJECT_ROOT / "ml-service" / "models")))
CHURN_MODEL_PATH = MODEL_DIR / "churn_model.pkl"
RECOMMENDER_PATH = MODEL_DIR / "recommender.pkl"
METRICS_PATH = MODEL_DIR / "metrics.json"
HISTORY_PATH = MODEL_DIR / "metrics_history.jsonl"

# A customer has churned if they neither order nor visit during this many days.
CHURN_HORIZON_DAYS = 90
# Calibrated probability cut-offs for the risk bands shown to administrators.
RISK_MEDIUM_FROM = 0.30
RISK_HIGH_FROM = 0.60
# Probability at which accuracy, precision and recall are measured.
DECISION_THRESHOLD = 0.5

RECOMMENDATION_K = 5  # A top-5 list; with 20 products a top-10 list would be half the shop.
