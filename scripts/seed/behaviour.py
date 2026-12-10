"""Synthetic customer behaviour for the demo store.

There is no real sales history, so this module simulates one. Each customer gets
hidden traits (engagement, satisfaction, a taste archetype and a planned lifetime),
then visits, browses, buys and reviews until they leave.

The simulation is designed so the ML problem is learnable but not trivial:
  * customers fade before they leave, which gives churn models a real signal;
  * some departures are pure chance, so no model can be perfect;
  * archetypes prefer specific items, so collaborative filtering has signal that
    product attributes alone cannot fully explain;
  * some demographic fields are missing or invalid, so data cleaning has work to do.

All metrics trained on this data describe the simulation, not a real business.
"""
from __future__ import annotations

import hashlib
from collections import defaultdict
from dataclasses import dataclass, field
from datetime import datetime, timedelta

import numpy as np

GIVEN_F = ["Amina", "Hodan", "Fadumo", "Sahra", "Ifrah", "Nimco", "Ayaan", "Hibo", "Ubah", "Warsan", "Deqa", "Filsan",
           "Maryan", "Zamzam", "Idil", "Sagal", "Muna", "Leyla", "Khadija", "Asha"]
GIVEN_M = ["Ahmed", "Mohamed", "Abdi", "Hassan", "Yusuf", "Omar", "Ali", "Ibrahim", "Liban", "Guled", "Mustafa", "Ismail",
           "Bashir", "Farah", "Jama", "Dahir", "Khalid", "Suleiman", "Abdirahman", "Nur"]
FAMILY = ["Warsame", "Abdullahi", "Hersi", "Jama", "Muse", "Duale", "Egal", "Farah", "Gedi", "Mohamud", "Roble", "Samatar",
          "Aden", "Barre", "Nuur", "Ismail", "Elmi", "Osman", "Yasin", "Haji"]
CITIES = ["Mogadishu", "Hargeisa", "Bosaso", "Kismayo", "Baidoa", "Garowe", "Burao", "Berbera", "Nairobi", "Djibouti"]
CITY_WEIGHTS = [0.3, 0.2, 0.08, 0.07, 0.06, 0.06, 0.06, 0.05, 0.08, 0.04]

DEVICE_TYPES = ["Desktop", "Mobile", "Tablet"]
BROWSERS = ["Chrome", "Edge", "Safari", "Firefox"]
OS_BY_DEVICE = {"Desktop": ["Windows", "macOS"], "Mobile": ["Android", "iOS"], "Tablet": ["iPadOS", "Android"]}
PAYMENT_METHODS = ["CASH_ON_DELIVERY", "MOBILE_MONEY", "CARD"]
REVIEW_TITLES = {
    5: ["Exactly what we wanted", "Beautiful and solid", "Worth every dollar"],
    4: ["Very happy overall", "Good quality", "Looks great at home"],
    3: ["Decent for the price", "Fine, not amazing", "Does the job"],
    2: ["Expected better", "Finish was disappointing", "Delivery let it down"],
    1: ["Would not buy again", "Arrived damaged", "Poor quality"],
}
REVIEW_BODIES = {
    5: "Sturdy, well finished and it looks even better in the room than in the photos.",
    4: "Good build and easy to live with. A small mark on one side, but nothing that bothers us.",
    3: "It is fine for everyday use. The colour is slightly different from what we expected.",
    2: "Assembly took longer than promised and the finish feels cheaper than the price suggests.",
    1: "It arrived with visible damage and sorting it out took weeks.",
}


@dataclass
class SeedData:
    users: list[dict] = field(default_factory=list)
    profiles: list[dict] = field(default_factory=list)
    preferences: list[dict] = field(default_factory=list)
    devices: list[dict] = field(default_factory=list)
    metrics: list[dict] = field(default_factory=list)
    orders: list[dict] = field(default_factory=list)
    order_items: list[dict] = field(default_factory=list)
    payments: list[dict] = field(default_factory=list)
    wishlist: list[dict] = field(default_factory=list)
    reviews: list[dict] = field(default_factory=list)
    events: list[dict] = field(default_factory=list)


def _archetypes(rng: np.random.Generator, products: list[dict], count: int = 10) -> np.ndarray:
    """Return an archetype-by-item probability matrix."""
    styles = sorted({p["style"] for p in products})
    categories = sorted({p["category"] for p in products})
    style_idx = np.array([styles.index(p["style"]) for p in products])
    cat_idx = np.array([categories.index(p["category"]) for p in products])
    prices = np.log(np.array([p["price"] for p in products]))
    # Compare prices within a product type so a cheap sofa counts as cheap.
    z = np.zeros_like(prices)
    for kind in {p["type"] for p in products}:
        mask = np.array([p["type"] == kind for p in products])
        z[mask] = (prices[mask] - prices[mask].mean()) / (prices[mask].std() + 1e-6)

    matrix = np.zeros((count, len(products)))
    for a in range(count):
        style_pref = rng.normal(0, 1.2, len(styles))
        cat_pref = rng.normal(0, 0.9, len(categories))
        price_pref = rng.normal(0, 0.7)
        # Item-level taste that attributes cannot explain: the signal only CF can use.
        idiosyncratic = rng.normal(0, 1.5, len(products))
        logits = style_pref[style_idx] + cat_pref[cat_idx] + price_pref * z + idiosyncratic
        p = np.exp(logits - logits.max())
        matrix[a] = p / p.sum()
    return matrix


def _make_order_number(rng: np.random.Generator, when: datetime) -> str:
    alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return f"NH-{when:%y%m%d}-" + "".join(rng.choice(list(alphabet), size=6))


def _payment_for(order: dict, side: np.random.Generator, now: datetime) -> dict:
    """The payment row that the checkout and admin rules would have produced for this order."""
    method, status, placed = order["payment_method"], order["status"], order["placed_at"]
    if status == "CANCELLED":
        state = "VOIDED" if method == "CASH_ON_DELIVERY" else "REFUNDED"
        order["cancelled_at"] = min(placed + timedelta(hours=float(side.uniform(2, 40))), now)
        changed = order["cancelled_at"]
    elif status == "DELIVERED":
        state = "PAID"
        order["delivered_at"] = min(placed + timedelta(days=float(side.uniform(2, 7))), now)
        changed = order["delivered_at"] if method == "CASH_ON_DELIVERY" else placed
    else:
        state = "PENDING" if method == "CASH_ON_DELIVERY" else "PAID"
        changed = placed
    reference = "PAY-" + hashlib.sha1(order["order_number"].encode()).hexdigest()[:12].upper()
    return {"order_id": order["id"], "method": method, "status": state, "amount": order["total"],
            "reference": reference, "created_at": placed, "updated_at": changed}


def simulate(rng: np.random.Generator, products: list[dict], now: datetime, n_customers: int,
             password_hash: str) -> SeedData:
    data = SeedData()
    archetypes = _archetypes(rng, products)
    n_items = len(products)
    quality = np.array([p["_quality"] for p in products])
    used_order_numbers: set[str] = set()
    reviewed: set[tuple[int, str]] = set()
    product_sold: dict[str, int] = defaultdict(int)
    # Payments and wishlists use their own generator so they never shift the main behaviour draws.
    side = np.random.default_rng(97)
    first_id = 3  # Ids 1 and 2 are the demo admin and demo customer.

    for offset in range(n_customers):
        uid = first_id + offset
        is_female = rng.random() < 0.52
        given = str(rng.choice(GIVEN_F if is_female else GIVEN_M))
        full_name = f"{given} {rng.choice(FAMILY)}"
        email = f"customer{uid:04d}@nidaam.example"

        # Sign-ups grow over time: squaring the draw favours recent months.
        age_days = float(30 + (rng.random() ** 1.4) * 760)
        if rng.random() < 0.08:
            age_days = float(rng.uniform(2, 30))
        registered = now - timedelta(days=age_days)

        engagement = float(rng.beta(2.2, 2.8))
        satisfaction = float(rng.beta(5, 2))
        archetype = int(rng.integers(len(archetypes)))
        budget = float(rng.lognormal(0, 0.35))
        # Personal multiplicative taste around the archetype.
        item_probs = archetypes[archetype] * rng.lognormal(0, 0.45, n_items)
        price_arr = np.array([p["price"] for p in products])
        item_probs = item_probs * np.exp(-np.maximum(0, price_arr / (900 * budget) - 1))
        item_probs /= item_probs.sum()

        monthly_hazard = 0.015 + 0.09 * (1 - engagement) ** 1.3 + 0.05 * (1 - satisfaction)
        life_days = float(rng.exponential(30.0 / monthly_hazard))
        if rng.random() < 0.18:  # One-and-done visitors leave almost immediately.
            life_days = float(rng.exponential(18))
        leave_at = registered + timedelta(days=life_days)
        sessions_per_week = 0.15 + 2.4 * engagement ** 1.4

        n_devices = 1 + int(rng.binomial(3, min(0.75, 0.15 + engagement * 0.7)))
        devices = []
        for d in range(n_devices):
            kind = DEVICE_TYPES[0 if d == 0 and rng.random() < 0.5 else int(rng.choice(3, p=[0.25, 0.6, 0.15]))]
            devices.append((kind, str(rng.choice(BROWSERS)), str(rng.choice(OS_BY_DEVICE[kind])), f"{uid}-{d}"))
        device_seen: dict[int, tuple[datetime, datetime]] = {}

        # Demographics, with realistic gaps and a few invalid values for cleaning.
        age = int(np.clip(rng.normal(37, 11), 18, 78))
        dob = (now - timedelta(days=int(age * 365.25 + rng.integers(0, 360)))).date()
        gender = "Female" if is_female else "Male"
        marital = str(rng.choice(["Married", "Single", "Divorced"], p=[0.6, 0.33, 0.07]))
        if rng.random() < 0.06:
            gender = None
        if rng.random() < 0.08:
            marital = None
        if rng.random() < 0.05:
            dob = None
        elif rng.random() < 0.01:
            dob = (now - timedelta(days=int(rng.integers(100, 2000)))).date()  # Implausibly young.
        city = str(rng.choice(CITIES, p=CITY_WEIGHTS))

        # Preferred categories are what a customer states at sign-up.
        cat_probs = defaultdict(float)
        for p_idx, p in enumerate(products):
            cat_probs[p["category"]] += item_probs[p_idx]
        ordered = sorted(cat_probs, key=cat_probs.get, reverse=True)
        chosen = ordered[: int(rng.integers(1, 4))] if rng.random() < 0.8 else []
        data.preferences += [{"user_id": uid, "category": c} for c in chosen]

        data.users.append({"id": uid, "email": email, "password_hash": password_hash, "full_name": full_name,
                           "role": "CUSTOMER", "enabled": 1, "failed_login_attempts": 0, "locked_until": None,
                           "created_at": registered, "last_login_at": None})
        data.profiles.append({"user_id": uid, "gender": gender, "date_of_birth": dob, "marital_status": marital,
                              "phone": f"+252 61 {rng.integers(1000000, 9999999)}", "address_line": f"{rng.integers(1, 200)} Maka Al-Mukarama Road",
                              "city": city, "updated_at": registered})

        orders_count, spent, first_order, last_order, offers = 0, 0.0, None, None, 0
        saved: set[str] = set()
        last_login = None
        t = registered
        sid = 0
        while True:
            # Activity fades during the 45 days before a customer leaves.
            days_left = (leave_at - t).total_seconds() / 86400
            fade = 1.0 if days_left > 45 else max(0.18, days_left / 45)
            rate = max(sessions_per_week * fade, 0.02) / 7.0
            t = t + timedelta(days=float(rng.exponential(1.0 / rate)))
            if t >= now:
                break
            if t >= leave_at:
                # A small share of departed customers come back once, which adds label noise.
                if rng.random() < 0.09:
                    t = t + timedelta(days=float(rng.uniform(20, 240)))
                    if t >= now:
                        break
                    leave_at = t + timedelta(days=float(rng.exponential(25)))
                else:
                    break

            sid += 1
            session_id = f"s{uid}-{sid}"
            device_index = int(rng.integers(len(devices)))
            device_type = devices[device_index][0]
            first_seen, _ = device_seen.get(device_index, (t, t))
            device_seen[device_index] = (first_seen, t)
            last_login = t
            clock = t

            def emit(event_type: str, product: dict | None = None, query: str | None = None) -> None:
                nonlocal clock
                clock = clock + timedelta(seconds=float(rng.uniform(8, 140)))
                data.events.append({"userId": uid, "sessionId": session_id, "eventType": event_type,
                                    "productId": product["_id"] if product else None,
                                    "category": product["category"] if product else None,
                                    "query": query, "deviceType": device_type, "ts": min(clock, now)})

            emit("LOGIN")
            emit("PAGE_VIEW")
            views = 1 + int(rng.poisson(1.5 + 2.2 * engagement))
            viewed = rng.choice(n_items, size=min(views, n_items), replace=False, p=item_probs)
            if rng.random() < 0.3:
                first = products[int(viewed[0])]
                emit("SEARCH", query=str(rng.choice([first["typeName"].lower(), first["style"].lower(), first["material"].split()[0].lower()])))

            cart: list[int] = []
            for idx in viewed:
                product = products[int(idx)]
                emit("PRODUCT_VIEW", product)
                if product["_id"] not in saved and side.random() < 0.03 + 0.05 * engagement:
                    saved.add(product["_id"])
                    data.wishlist.append({"user_id": uid, "product_id": product["_id"], "added_at": min(clock, now)})
                    data.events.append({"userId": uid, "sessionId": session_id, "eventType": "WISHLIST_ADD",
                                        "productId": product["_id"], "category": product["category"],
                                        "query": None, "deviceType": device_type, "ts": min(clock, now)})
                if rng.random() < 0.10 + 0.22 * engagement:
                    emit("ADD_TO_CART", product)
                    cart.append(int(idx))
                    if rng.random() < 0.12:
                        emit("REMOVE_FROM_CART", product)
                        cart.pop()

            if cart and rng.random() < 0.30 + 0.35 * satisfaction:
                when = min(clock + timedelta(minutes=float(rng.uniform(1, 9))), now)
                order_id = len(data.orders) + 1
                number = _make_order_number(rng, when)
                while number in used_order_numbers:
                    number = _make_order_number(rng, when)
                used_order_numbers.add(number)

                subtotal, lines = 0.0, []
                for idx in cart:
                    p = products[idx]
                    qty = 1 if p["type"] not in {"dining-chair", "nightstand"} else int(rng.choice([1, 2, 4], p=[0.5, 0.35, 0.15]))
                    line_total = round(p["price"] * qty, 2)
                    subtotal += line_total
                    lines.append({"order_id": order_id, "product_id": p["_id"], "product_name": p["name"],
                                  "category": p["category"], "unit_price": p["price"], "quantity": qty, "line_total": line_total})
                    product_sold[p["_id"]] += qty
                    emit("PURCHASE", p)

                discount = 0.0
                promo = None
                if rng.random() < 0.18:
                    percent = int(rng.choice([5, 10, 15]))
                    discount = round(subtotal * percent / 100.0, 2)
                    promo = f"WELCOME{percent}"
                shipping = 0.0 if subtotal >= 500 else 39.0
                total = round(subtotal - discount + shipping, 2)
                cancelled = rng.random() < 0.04
                delivered = (now - when).days > 7
                status = "CANCELLED" if cancelled else ("DELIVERED" if delivered else "CONFIRMED")
                data.orders.append({"id": order_id, "order_number": number, "user_id": uid, "status": status,
                                    "subtotal": round(subtotal, 2), "discount_amount": discount, "shipping_fee": shipping,
                                    "total": total, "promo_code": promo, "payment_method": str(rng.choice(PAYMENT_METHODS)),
                                    "ship_full_name": full_name, "ship_phone": "+252 61 0000000",
                                    "ship_address": "Delivery address on file", "ship_city": city, "placed_at": when,
                                    "delivered_at": None, "cancelled_at": None})
                data.payments.append(_payment_for(data.orders[-1], side, now))
                data.order_items += lines

                if not cancelled:
                    orders_count += 1
                    spent += total
                    first_order = first_order or when
                    last_order = when
                    if promo:
                        offers += 1

                    for idx in cart:
                        p = products[idx]
                        if rng.random() > 0.38 or (uid, p["_id"]) in reviewed:
                            continue
                        review_time = when + timedelta(days=float(rng.uniform(6, 25)))
                        if review_time >= now:
                            continue
                        raw = 1.2 + 3.9 * (0.55 * quality[idx] + 0.45 * satisfaction) + float(rng.normal(0, 0.55))
                        rating = int(np.clip(round(raw), 1, 5))
                        reviewed.add((uid, p["_id"]))
                        data.reviews.append({"productId": p["_id"], "userId": uid, "authorName": full_name, "rating": rating,
                                             "title": str(rng.choice(REVIEW_TITLES[rating])), "body": REVIEW_BODIES[rating],
                                             "verifiedPurchase": True, "createdAt": review_time})
                        # A poor experience can bring the departure forward.
                        if rating <= 2 and rng.random() < 0.55:
                            leave_at = min(leave_at, review_time + timedelta(days=float(rng.exponential(30))))

        for d_idx, (first_seen, last_seen) in device_seen.items():
            kind, browser, os_name, key = devices[d_idx]
            data.devices.append({"user_id": uid, "device_key_hash": hashlib.sha256(key.encode()).hexdigest(), "device_type": kind,
                                 "browser": browser, "os": os_name, "first_seen_at": first_seen, "last_seen_at": last_seen})

        data.users[-1]["last_login_at"] = last_login
        data.metrics.append({"user_id": uid, "total_orders": orders_count, "total_spent": round(spent, 2),
                             "avg_order_value": round(spent / orders_count, 2) if orders_count else 0.0, "offers_redeemed": offers,
                             "first_order_at": first_order, "last_order_at": last_order, "updated_at": now})

    _apply_product_aggregates(products, data, product_sold)
    return data


def _apply_product_aggregates(products: list[dict], data: SeedData, sold: dict[str, int]) -> None:
    ratings: dict[str, list[int]] = defaultdict(list)
    for review in data.reviews:
        ratings[review["productId"]].append(review["rating"])
    for product in products:
        scores = ratings.get(product["_id"], [])
        product["ratingCount"] = len(scores)
        product["ratingAvg"] = round(float(np.mean(scores)), 2) if scores else 0.0
        product["soldCount"] = int(sold.get(product["_id"], 0))
