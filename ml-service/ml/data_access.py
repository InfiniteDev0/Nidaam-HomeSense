"""Read-only access to MySQL and MongoDB, returning raw pandas frames."""
from __future__ import annotations

from dataclasses import dataclass
from typing import Sequence

import pandas as pd
from pymongo import MongoClient
from pymongo.database import Database
from sqlalchemy import URL, Engine, bindparam, create_engine, text

from . import settings

# Clickstream events that say something about a customer's taste in a product.
SIGNAL_EVENTS = ("PRODUCT_VIEW", "WISHLIST_ADD", "ADD_TO_CART", "PURCHASE")

_engine: Engine | None = None
_mongo: MongoClient | None = None


def engine() -> Engine:
    global _engine
    if _engine is None:
        url = URL.create("mysql+pymysql", username=settings.MYSQL_USER, password=settings.MYSQL_PASSWORD,
                         host=settings.MYSQL_HOST, port=settings.MYSQL_PORT, database=settings.MYSQL_DATABASE)
        _engine = create_engine(url, pool_pre_ping=True, pool_size=3, max_overflow=2)
    return _engine


def mongo() -> Database:
    global _mongo
    if _mongo is None:
        _mongo = MongoClient(settings.MONGODB_URI, serverSelectionTimeoutMS=3000)
    return _mongo[settings.MONGODB_DATABASE]


@dataclass
class RawData:
    customers: pd.DataFrame
    devices: pd.DataFrame
    orders: pd.DataFrame
    order_items: pd.DataFrame
    sessions: pd.DataFrame
    reviews: pd.DataFrame


def _read(sql: str, user_ids: Sequence[int] | None, ) -> pd.DataFrame:
    statement = text(sql.replace("{{filter}}", "AND u.id IN :ids" if user_ids is not None else ""))
    params = {}
    if user_ids is not None:
        statement = statement.bindparams(bindparam("ids", expanding=True))
        params["ids"] = list(user_ids)
    with engine().connect() as connection:
        return pd.read_sql(statement, connection, params=params)


def load_raw(user_ids: Sequence[int] | None = None) -> RawData:
    """Load every record the churn features need, optionally for selected customers."""
    customers = _read("""
        SELECT u.id AS user_id, u.created_at AS registered_at, p.gender, p.date_of_birth, p.marital_status, p.city,
               (SELECT COUNT(*) FROM user_preferred_categories c WHERE c.user_id = u.id) AS n_preferred_categories
        FROM users u LEFT JOIN customer_profiles p ON p.user_id = u.id
        WHERE u.role = 'CUSTOMER' {{filter}}""", user_ids)
    devices = _read("""
        SELECT d.user_id, d.first_seen_at FROM user_devices d JOIN users u ON u.id = d.user_id
        WHERE 1 = 1 {{filter}}""", user_ids)
    orders = _read("""
        SELECT o.id AS order_id, o.user_id, o.placed_at, o.subtotal, o.discount_amount, o.total, o.promo_code
        FROM orders o JOIN users u ON u.id = o.user_id
        WHERE o.status <> 'CANCELLED' {{filter}}""", user_ids)
    order_items = _read("""
        SELECT o.user_id, o.placed_at, i.category, i.quantity
        FROM order_items i JOIN orders o ON o.id = i.order_id JOIN users u ON u.id = o.user_id
        WHERE o.status <> 'CANCELLED' {{filter}}""", user_ids)
    return RawData(customers=customers, devices=devices, orders=orders, order_items=order_items,
                   sessions=_load_sessions(user_ids), reviews=_load_reviews(user_ids))


def _load_sessions(user_ids: Sequence[int] | None) -> pd.DataFrame:
    match: dict = {"userId": {"$ne": None}}
    if user_ids is not None:
        match["userId"] = {"$in": [int(u) for u in user_ids]}

    def count(event: str) -> dict:
        return {"$sum": {"$cond": [{"$eq": ["$eventType", event]}, 1, 0]}}

    pipeline = [
        {"$match": match},
        {"$group": {"_id": {"u": "$userId", "s": "$sessionId"}, "start": {"$min": "$ts"},
                    "views": count("PRODUCT_VIEW"), "cart_adds": count("ADD_TO_CART"),
                    "purchases": count("PURCHASE"), "searches": count("SEARCH")}},
        {"$project": {"_id": 0, "user_id": "$_id.u", "session_id": "$_id.s", "start": 1, "views": 1,
                      "cart_adds": 1, "purchases": 1, "searches": 1}},
    ]
    rows = list(mongo().clickstream_events.aggregate(pipeline, allowDiskUse=True))
    columns = ["user_id", "session_id", "start", "views", "cart_adds", "purchases", "searches"]
    return pd.DataFrame(rows, columns=columns)


def _load_reviews(user_ids: Sequence[int] | None) -> pd.DataFrame:
    query = {"userId": {"$in": [int(u) for u in user_ids]}} if user_ids is not None else {}
    rows = list(mongo().reviews.find(query, {"_id": 0, "userId": 1, "rating": 1, "createdAt": 1}))
    frame = pd.DataFrame(rows, columns=["userId", "rating", "createdAt"])
    return frame.rename(columns={"userId": "user_id", "createdAt": "created_at"})


def load_interactions() -> pd.DataFrame:
    """Implicit-feedback events used to train the recommender."""
    cursor = mongo().clickstream_events.find(
        {"userId": {"$ne": None}, "productId": {"$ne": None},
         "eventType": {"$in": list(SIGNAL_EVENTS)}},
        {"_id": 0, "userId": 1, "productId": 1, "eventType": 1, "ts": 1})
    frame = pd.DataFrame(list(cursor), columns=["userId", "productId", "eventType", "ts"])
    return frame.rename(columns={"userId": "user_id", "productId": "product_id", "eventType": "event_type"})


def load_products() -> pd.DataFrame:
    fields = {"name": 1, "category": 1, "type": 1, "typeName": 1, "style": 1, "material": 1, "collection": 1,
              "tags": 1, "price": 1, "createdAt": 1}
    rows = list(mongo().products.find({"active": True}, fields))
    frame = pd.DataFrame(rows)
    return frame.rename(columns={"_id": "product_id"})


def recent_user_events(user_id: int, limit: int = 200) -> list[dict]:
    """Latest behaviour for one customer, served by the (userId, ts) index."""
    return list(mongo().clickstream_events.find(
        {"userId": user_id, "productId": {"$ne": None},
         "eventType": {"$in": list(SIGNAL_EVENTS)}},
        {"_id": 0, "productId": 1, "eventType": 1, "ts": 1}).sort("ts", -1).limit(limit))
