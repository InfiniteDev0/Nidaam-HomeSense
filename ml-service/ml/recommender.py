"""Hybrid product recommender.

Blends four signals:
  * collaborative filtering - items bought and browsed by the same people;
  * content similarity - TF-IDF over product attributes, which also covers new items;
  * popularity - a small prior, and the main signal for brand-new customers;
  * the shopper's own interest - items they viewed or saved but have not bought yet.

Every signal reduces to an item-by-item matrix plus a popularity vector, so a live
request is a matrix-vector product over the customer's recent history.
"""
from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime

import numpy as np
import pandas as pd
from scipy import sparse
from sklearn.decomposition import TruncatedSVD
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics.pairwise import cosine_similarity

EVENT_WEIGHTS = {"PRODUCT_VIEW": 1.0, "WISHLIST_ADD": 2.0, "ADD_TO_CART": 3.0, "PURCHASE": 5.0}
HALF_LIFE_DAYS = 120.0
SHRINKAGE = 10.0
# Below this many distinct items, trust content more than co-behaviour.
FULL_CF_HISTORY = 5


@dataclass
class Config:
    cf_method: str = "knn"
    alpha: float = 0.7
    beta: float = 0.05
    # Weight on items the shopper already viewed or saved but has not bought. In a small shop most
    # purchases follow an earlier look, and the similarity matrices alone never score an item itself.
    gamma: float = 0.0


def _decay(ages_days: np.ndarray) -> np.ndarray:
    return 0.5 ** (np.maximum(ages_days, 0) / HALF_LIFE_DAYS)


def _normalise(values: np.ndarray) -> np.ndarray:
    top = values.max() if values.size else 0.0
    return values / top if top > 0 else values


class HybridRecommender:
    """Fit on behaviour and products; pickled whole for serving."""

    def __init__(self, config: Config | None = None):
        self.config = config or Config()
        self.item_ids: list[str] = []
        self.index: dict[str, int] = {}
        self.categories: np.ndarray = np.array([])
        self.cf_knn: np.ndarray = np.empty((0, 0))
        self.cf_svd: np.ndarray = np.empty((0, 0))
        self.content: np.ndarray = np.empty((0, 0))
        self.popularity: np.ndarray = np.array([])

    def fit(self, interactions: pd.DataFrame, products: pd.DataFrame, reference_time: datetime) -> "HybridRecommender":
        self.item_ids = products["product_id"].tolist()
        self.index = {item: i for i, item in enumerate(self.item_ids)}
        self.categories = products["category"].to_numpy()
        self.content = self._content_similarity(products)

        known = interactions[interactions["product_id"].isin(self.index)]
        matrix = self._interaction_matrix(known, reference_time)
        self.cf_knn = self._item_knn(matrix)
        self.cf_svd = self._svd_similarity(matrix)
        counts = np.asarray(matrix.sum(axis=0)).ravel()
        self.popularity = _normalise(np.log1p(counts))
        return self

    @staticmethod
    def _content_similarity(products: pd.DataFrame) -> np.ndarray:
        # Cheap, mid or premium within the room. A room with a single product counts as mid-priced.
        by_room = products.groupby("category")["price"]
        position = by_room.rank(method="first", pct=True)
        band = np.minimum(2, np.floor((position - 1e-9) * 3)).astype(int).where(by_room.transform("size") > 1, 1)
        documents = []
        for row, price_band in zip(products.itertuples(index=False), band):
            tags = " ".join(str(t).replace("-", "") for t in row.tags)
            kind = str(row.type).replace("-", "")
            # Repeating the type makes "alternatives" mostly other items of the same kind.
            documents.append(f"{kind} {kind} {kind} {row.category.replace('-', '')} {row.style} {row.style} "
                             f"{row.material} {tags} priceband{price_band}")
        tfidf = TfidfVectorizer(lowercase=True, token_pattern=r"[a-zA-Z0-9]+").fit_transform(documents)
        similarity = cosine_similarity(tfidf)
        np.fill_diagonal(similarity, 0.0)
        return similarity.astype(np.float32)

    def _interaction_matrix(self, interactions: pd.DataFrame, reference_time: datetime) -> sparse.csr_matrix:
        users = pd.Categorical(interactions["user_id"])
        items = interactions["product_id"].map(self.index).to_numpy()
        ages = (pd.Timestamp(reference_time) - pd.to_datetime(interactions["ts"])).dt.total_seconds().to_numpy() / 86400
        weights = interactions["event_type"].map(EVENT_WEIGHTS).to_numpy() * _decay(ages)
        matrix = sparse.coo_matrix((weights, (users.codes, items)), shape=(len(users.categories), len(self.item_ids))).tocsr()
        matrix.data = np.log1p(matrix.data)
        return matrix

    @staticmethod
    def _item_knn(matrix: sparse.csr_matrix) -> np.ndarray:
        """Cosine item similarity, shrunk so rarely co-seen items do not look identical."""
        items = matrix.T.tocsr()
        dot = np.asarray((items @ items.T).todense(), dtype=np.float64)
        norms = np.sqrt(np.clip(np.diag(dot), 0, None))
        denominator = np.outer(norms, norms) + SHRINKAGE
        similarity = dot / denominator
        np.fill_diagonal(similarity, 0.0)
        return similarity.astype(np.float32)

    @staticmethod
    def _svd_similarity(matrix: sparse.csr_matrix) -> np.ndarray:
        components = max(2, min(30, min(matrix.shape) - 1))
        svd = TruncatedSVD(n_components=components, random_state=42)
        svd.fit(matrix)
        similarity = cosine_similarity(svd.components_.T)
        np.fill_diagonal(similarity, 0.0)
        return np.clip(similarity, 0, None).astype(np.float32)

    # ------------------------------------------------------------------ scoring
    def history_vector(self, events: pd.DataFrame | list[dict], reference_time: datetime) -> np.ndarray:
        frame = pd.DataFrame(events)
        vector = np.zeros(len(self.item_ids), dtype=np.float32)
        if frame.empty:
            return vector
        frame = frame.rename(columns={"productId": "product_id", "eventType": "event_type"})
        frame = frame[frame["product_id"].isin(self.index)]
        if frame.empty:
            return vector
        ages = (pd.Timestamp(reference_time) - pd.to_datetime(frame["ts"])).dt.total_seconds().to_numpy() / 86400
        weights = frame["event_type"].map(EVENT_WEIGHTS).to_numpy() * _decay(ages)
        np.add.at(vector, frame["product_id"].map(self.index).to_numpy(), weights)
        return np.log1p(vector)

    def _cf_matrix(self, method: str) -> np.ndarray:
        return self.cf_svd if method == "svd" else self.cf_knn

    def score(self, history: np.ndarray, mode: str = "hybrid", config: Config | None = None) -> np.ndarray:
        cfg = config or self.config
        if mode == "popularity":
            return self.popularity.copy()
        if mode == "content":
            return _normalise(self.content @ history)
        if mode in ("knn", "svd"):
            return _normalise(self._cf_matrix(mode) @ history)
        cf = _normalise(self._cf_matrix(cfg.cf_method) @ history)
        content = _normalise(self.content @ history)
        confidence = min(1.0, float((history > 0).sum()) / FULL_CF_HISTORY)
        alpha = cfg.alpha * confidence
        return alpha * cf + (1 - alpha) * content + cfg.beta * self.popularity + cfg.gamma * _normalise(history.astype(np.float64))

    def recommend(self, history: np.ndarray, k: int, exclude: set[str], preferred_categories: list[str]) -> tuple[list[dict], str]:
        has_history = bool((history > 0).any())
        if has_history:
            scores, source = self.score(history), "hybrid"
        else:
            # Popularity is scaled to 0-1, so this puts every preferred room ahead of the rest.
            boost = np.isin(self.categories, preferred_categories).astype(np.float32) * 1.01
            scores, source = self.popularity + boost, "cold_start"
        scores = scores.copy()
        for item in exclude:
            position = self.index.get(item)
            if position is not None:
                scores[position] = -np.inf

        order = np.argsort(-scores)[:k]
        matrix = self._cf_matrix(self.config.cf_method) * self.config.alpha + self.content * (1 - self.config.alpha)
        results = []
        for position in order:
            if not np.isfinite(scores[position]):
                continue
            because = None
            if has_history:
                contribution = matrix[position] * history
                best = int(np.argmax(contribution))
                if contribution[best] > 0:
                    because = self.item_ids[best]
            results.append({"product_id": self.item_ids[position], "score": round(float(scores[position]), 4), "because_product_id": because})
        return results, source

    def similar(self, product_id: str, recent: list[str], k: int, exclude: set[str]) -> list[dict]:
        position = self.index.get(product_id)
        if position is None:
            return []
        scores = 0.65 * _normalise(self.content[position].astype(np.float64)) + 0.25 * _normalise(self._cf_matrix(self.config.cf_method)[position].astype(np.float64))
        # The rest of the browsing session nudges results toward what else has interested this shopper.
        recent_positions = [self.index[item] for item in recent if item in self.index and item != product_id]
        if recent_positions:
            scores = scores + 0.10 * _normalise(self.content[recent_positions].mean(axis=0).astype(np.float64))
        scores[position] = -np.inf
        for item in exclude:
            other = self.index.get(item)
            if other is not None:
                scores[other] = -np.inf
        order = np.argsort(-scores)[:k]
        return [{"product_id": self.item_ids[p], "score": round(float(scores[p]), 4)} for p in order if np.isfinite(scores[p])]
