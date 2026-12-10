"""Write the simulated catalogue and behaviour into MySQL and MongoDB."""
from __future__ import annotations

from datetime import date, datetime

from .behaviour import SeedData
from .catalog import TAXONOMY

BATCH = 2000


def _insert(cursor, table: str, rows: list[dict]) -> None:
    if not rows:
        return
    columns = list(rows[0])
    sql = f"INSERT INTO {table} ({', '.join(columns)}) VALUES ({', '.join(['%s'] * len(columns))})"
    for start in range(0, len(rows), BATCH):
        cursor.executemany(sql, [tuple(r[c] for c in columns) for r in rows[start:start + BATCH]])


def promote_demo_customer(data: SeedData, source_id: int, target_id: int, email: str, name: str, gender: str, birth_date: date,
                          password_hash: str) -> None:
    """Give a simulated customer's full history to a named demo account that can sign in."""
    for row in data.users:
        if row["id"] == source_id:
            row.update(id=target_id, email=email, full_name=name, password_hash=password_hash)
    for rows in (data.profiles, data.preferences, data.devices, data.metrics, data.orders, data.wishlist):
        for row in rows:
            if row["user_id"] == source_id:
                row["user_id"] = target_id
    for row in data.profiles:
        if row["user_id"] == target_id:
            row.update(gender=gender, date_of_birth=birth_date)
    for order in data.orders:
        if order["user_id"] == target_id:
            order["ship_full_name"] = name
    for row in data.reviews:
        if row["userId"] == source_id:
            row.update(userId=target_id, authorName=name)
    for row in data.events:
        if row["userId"] == source_id:
            row["userId"] = target_id


def choose_demo_customers(data: SeedData, now: datetime) -> tuple[int, int]:
    """Pick one loyal customer and one fading customer for the live demonstration."""
    prefs = {row["user_id"] for row in data.preferences}
    loyal, fading = None, None
    for m in sorted(data.metrics, key=lambda r: -r["total_orders"]):
        if m["last_order_at"] is None or m["user_id"] not in prefs:
            continue
        days = (now - m["last_order_at"]).days
        if loyal is None and 4 <= m["total_orders"] <= 12 and days <= 45:
            loyal = m["user_id"]
        elif fading is None and m["total_orders"] >= 2 and 75 <= days <= 200 and m["user_id"] != loyal:
            fading = m["user_id"]
        if loyal and fading:
            return loyal, fading
    raise RuntimeError("The simulation produced no suitable demo customers.")


def seed_mysql(connection, data: SeedData, admin_row: dict) -> None:
    with connection.cursor() as cursor:
        _insert(cursor, "users", [admin_row])
        # Parents are inserted before children to satisfy foreign keys.
        _insert(cursor, "users", sorted(data.users, key=lambda r: r["id"]))
        _insert(cursor, "customer_profiles", data.profiles)
        _insert(cursor, "user_preferred_categories", data.preferences)
        _insert(cursor, "user_devices", data.devices)
        _insert(cursor, "customer_metrics", data.metrics)
        _insert(cursor, "wishlist_items", data.wishlist)
        _insert(cursor, "orders", data.orders)
        _insert(cursor, "order_items", data.order_items)
        _insert(cursor, "payments", data.payments)
    connection.commit()


def seed_mongo(db, products: list[dict], data: SeedData) -> None:
    db.categories.insert_many(TAXONOMY)
    db.products.insert_many([{k: v for k, v in p.items() if not k.startswith("_") or k == "_id"} for p in products])
    if data.reviews:
        db.reviews.insert_many(data.reviews, ordered=False)
    for start in range(0, len(data.events), 20000):
        db.clickstream_events.insert_many(data.events[start:start + 20000], ordered=False)
