"""End-to-end test of the running system over real HTTP.

Start the system first, then run `python manage.py smoke`. It follows the evaluation
demo path: a customer signs in and receives recommendations, and an administrator
reviews churn predictions and sends a retention alert. Business rules are checked
through the REST API; the storefront pages are then loaded with the same sign-in.

It writes to the demo databases (one test customer and a few orders). The test product it
adds is deleted again at the end.
"""
from __future__ import annotations

import hashlib
import hmac
import json
import base64
import os
import statistics
import sys
import time
import uuid

import httpx
from pymongo import MongoClient

WEB = f"http://127.0.0.1:{os.environ['WEB_PORT']}"
API = f"http://127.0.0.1:{os.environ['API_PORT']}/api"
ML = f"http://127.0.0.1:{os.environ['ML_SERVICE_PORT']}"
SECRET = os.environ["ML_SERVICE_SECRET"]
ADMIN = (os.environ["DEMO_ADMIN_EMAIL"], os.environ["DEMO_ADMIN_PASSWORD"])
CUSTOMER = (os.environ["DEMO_CUSTOMER_EMAIL"], os.environ["DEMO_CUSTOMER_PASSWORD"])
AGENT = "Mozilla/5.0 (Windows NT 10.0) Chrome/120.0 SmokeTest"

passed = 0
failures: list[str] = []


def check(name: str, condition: bool, detail: object = "") -> bool:
    global passed
    if condition:
        passed += 1
        print(f"  PASS  {name}")
    else:
        failures.append(name)
        print(f"  FAIL  {name}  {str(detail)[:300]}")
    return condition


def shown(response: httpx.Response) -> str:
    """Page text without the empty comments React puts between joined text and values."""
    return response.text.replace("<!-- -->", "")


class Shopper:
    """One browser: the same visit and device keys for API calls and page loads."""

    def __init__(self) -> None:
        self.visit = f"v-smoke-{uuid.uuid4().hex[:8]}"
        self.device = uuid.uuid4().hex
        self.token: str | None = None
        headers = {"User-Agent": AGENT, "X-Visit-Id": self.visit, "X-Device-Key": self.device}
        self.api = httpx.Client(base_url=API, timeout=30, headers=headers)
        self.web = httpx.Client(base_url=WEB, timeout=30, follow_redirects=False, headers={"User-Agent": AGENT})

    def sign_in(self, email: str, password: str) -> httpx.Response:
        response = self.api.post("/auth/login", json={"email": email, "password": password})
        if response.status_code == 200:
            self.token = response.json()["token"]
            self.api.headers["Authorization"] = f"Bearer {self.token}"
            self.web.cookies.set("nhs_token", self.token)
        return response

    def page(self, path: str, **params) -> httpx.Response:
        return self.web.get(path, params=params or None)

    def close(self) -> None:
        self.api.close()
        self.web.close()


ML_CLIENT = httpx.Client(base_url=ML, timeout=30)


def signed_post(path: str, payload: dict, secret: str = SECRET, timestamp: int | None = None) -> httpx.Response:
    body = json.dumps(payload).encode()
    stamp = str(int(time.time()) if timestamp is None else timestamp)
    canonical = "\n".join([stamp, "POST", path, hashlib.sha256(body).hexdigest()])
    signature = hmac.new(secret.encode(), canonical.encode(), hashlib.sha256).hexdigest()
    return ML_CLIENT.post(path, content=body, headers={"Content-Type": "application/json", "X-Nidaam-Timestamp": stamp, "X-Nidaam-Signature": signature})


def storefront() -> str:
    print("\nCatalogue (guest)")
    s = Shopper()
    check("home page loads", s.page("/").status_code == 200)
    listing = s.api.get("/catalog/products", params={"category": "living-room", "minPrice": 100, "maxPrice": 1500, "sort": "price_asc"}).json()
    prices = [p["price"] for p in listing["items"]]
    check("catalogue filters by room and price", listing["items"] and all(p["category"] == "living-room" and 100 <= p["price"] <= 1500 for p in listing["items"]))
    check("price sort is ascending", prices == sorted(prices))
    product = listing["items"][0]["id"]
    check("full-text search finds products", any(p["id"].startswith("NH-SOF") for p in s.api.get("/catalog/products", params={"q": "sofa"}).json()["items"]))
    check("partial-word search finds products", s.api.get("/catalog/products", params={"q": "sof"}).json()["totalItems"] > 0)
    check("tag filter works", all("solid-wood" in p["tags"] for p in s.api.get("/catalog/products", params={"tags": "solid-wood"}).json()["items"]))
    page = s.page(f"/product/{product}")
    check("product page shows specifications and stock", page.status_code == 200 and "Specifications" in page.text and "class=\"stock" in page.text)
    check("catalogue page renders results", "/product/NH-" in s.page("/catalog", q="oak").text)
    stock = s.api.get(f"/catalog/products/{product}/stock")
    check("live stock endpoint responds", stock.status_code == 200 and "stock" in stock.json())
    check("similar items are returned", len(s.api.get(f"/catalog/products/{product}/similar").json()) > 0)
    check("guests see popular items instead of personal picks", s.api.get("/recommendations").json()["title"] == "Popular right now")
    check("product art is drawn", s.web.get("/media/art/sofa", params={"m": "B2603E", "a": "6E4A32"}).headers.get("content-type", "").startswith("image/svg"))
    cart = s.page("/cart")
    check("cart page sends guests to sign in", cart.status_code in (302, 303, 307) and "/login" in cart.headers.get("location", ""))
    check("cart API needs a sign-in", s.api.get("/cart").status_code == 401)
    check("unknown product shows not-found page", s.page("/product/NOPE").status_code == 404)
    headers = s.page("/").headers
    check("pages carry a content security policy", "frame-ancestors 'none'" in headers.get("content-security-policy", "") and headers.get("x-frame-options") == "DENY")
    s.close()
    return product


def registration() -> tuple[str, int]:
    print("\nRegistration and access control")
    email = f"smoke-{uuid.uuid4().hex[:10]}@nidaam.example"
    s = Shopper()
    weak = s.api.post("/auth/register", json={"fullName": "Smoke Test", "email": email, "password": "short", "confirmPassword": "short"})
    check("weak password is rejected", weak.status_code == 400 and "password" in weak.json()["fields"])
    mismatch = s.api.post("/auth/register", json={"fullName": "Smoke Test", "email": email, "password": "Smoke1234", "confirmPassword": "Smoke9999"})
    check("mismatched passwords are rejected", mismatch.status_code == 400 and "confirmPassword" in mismatch.json()["fields"])
    form = {"fullName": "Smoke Test", "email": email, "password": "Smoke1234", "confirmPassword": "Smoke1234", "gender": "Female", "city": "Hargeisa",
            "preferredCategories": ["office"]}
    created = s.api.post("/auth/register", json=form)
    check("new customer can register and is signed in", created.status_code == 201 and created.json()["token"])
    duplicate = s.api.post("/auth/register", json=form)
    check("duplicate email is rejected", duplicate.status_code == 409 and "already exists" in duplicate.json()["fields"].get("email", ""))
    check("wrong password is rejected", s.api.post("/auth/login", json={"email": email, "password": "Wrong1234"}).status_code == 401)
    check("new customer can sign in", s.sign_in(email, "Smoke1234").status_code == 200)
    user_id = s.api.get("/auth/me").json()["id"]
    account = s.api.get("/account").json()
    check("profile records tenure and the device", account["tenureLabel"] and any(d["os"] == "Windows" for d in account["devices"]))
    check("profile page renders", "Devices registered" in s.page("/profile").text)
    check("customer is blocked from the admin API", s.api.get("/admin/dashboard").status_code == 403)
    check("customer is blocked from the admin portal", s.page("/admin").status_code == 404)
    cold = s.api.get("/recommendations").json()
    check("new customer gets a feed from preferred rooms", len(cold["items"]) > 0)
    s.close()
    return email, user_id


def shopping(fallback: str) -> tuple[str, str, int]:
    print("\nDemo customer: recommendations, wishlist, cart and checkout")
    s = Shopper()
    check("demo customer can sign in", s.sign_in(*CUSTOMER).status_code == 200)
    feed = s.api.get("/recommendations").json()
    check("recommended-for-you feed is personalised", feed["title"] == "Recommended for you", feed["title"])
    check("feed explains its picks", any(item["becauseOf"] for item in feed["items"]))
    check("home page shows the personal shelf", "Recommended for you" in s.page("/").text)
    # Repeated runs buy stock, so pick a piece that is still in stock.
    product = next((item["product"]["id"] for item in feed["items"] if item["product"]["stock"] > 0), fallback)
    before = s.api.get(f"/catalog/products/{product}/stock").json()["stock"]
    orders_before = s.api.get("/account").json()["totalOrders"]

    check("item can be saved to the wishlist", s.api.put(f"/wishlist/{product}").status_code == 204)
    check("wishlist lists the item", any(p["id"] == product for p in s.api.get("/wishlist").json()))
    check("wishlist page renders", product in s.page("/wishlist").text)
    check("item can be removed from the wishlist", s.api.delete(f"/wishlist/{product}").status_code == 204)

    added = s.api.post("/cart/items", json={"productId": product, "quantity": 1})
    check("item can be added to the cart", added.status_code == 200 and any(l["product"]["id"] == product for l in added.json()["lines"]))
    check("cart page shows the item", product in s.page("/cart").text)
    check("cart item leaves the recommendation feed", all(i["product"]["id"] != product for i in s.api.get("/recommendations").json()["items"]))
    check("checkout page loads", "simulated checkout" in s.page("/checkout").text)
    incomplete = s.api.post("/checkout", json={"shipFullName": "", "shipPhone": "", "shipAddress": "", "shipCity": "", "paymentMethod": "CARD"})
    check("incomplete delivery details are rejected", incomplete.status_code == 400 and "shipAddress" in incomplete.json()["fields"])
    placed = s.api.post("/checkout", json={"shipFullName": "Amina Warsame", "shipPhone": "+252 61 0000000", "shipAddress": "1 Road",
                                           "shipCity": "Hargeisa", "paymentMethod": "CASH_ON_DELIVERY"})
    check("order can be placed", placed.status_code == 201, placed.text[:200])
    number = placed.json().get("orderNumber", "") if placed.status_code == 201 else ""
    order = s.api.get(f"/orders/{number}").json()
    check("cash on delivery is recorded as a pending payment", order.get("payment", {}).get("status") == "PENDING")
    check("order confirmation page shows", "Your order is confirmed" in s.page(f"/orders/{number}", placed="1").text)
    check("stock was decremented", s.api.get(f"/catalog/products/{product}/stock").json()["stock"] == before - 1)
    check("customer metrics were updated", s.api.get("/account").json()["totalOrders"] == orders_before + 1)
    check("order history lists the order", any(o["orderNumber"] == number for o in s.api.get("/orders").json()["items"]))
    time.sleep(1.5)  # Clickstream writes are asynchronous.
    check("purchased item does not come back", all(i["product"]["id"] != product for i in s.api.get("/recommendations").json()["items"]))
    check("customer cannot open another customer's order", s.api.get("/orders/NH-000000-AAAAAA").status_code == 404)
    s.close()
    return number, product, before


def wait_for_scoring(s: Shopper) -> dict:
    for _ in range(90):
        screen = s.api.get("/admin/churn").json()
        if screen["run"] and not screen["scoringRunning"]:
            return screen
        time.sleep(2)
    return s.api.get("/admin/churn").json()


# The smallest real PNG (one pixel), so the check doesn't depend on any file being present.
PIXEL = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=")


def photo_round_trip(s: "Shopper", product: str) -> None:
    """Upload a photo, see the store serve it, make it the cover, then remove it again."""
    before = s.api.get(f"/admin/products/{product}").json()["product"]["photos"]
    added = s.api.post(f"/admin/products/{product}/photos", files=[("files", ("pixel.png", PIXEL, "image/png"))])
    check("administrator can upload a product photo", added.status_code == 200 and len(added.json()["photos"]) == len(before) + 1, added.text[:200])
    if added.status_code != 200:
        return
    name = added.json()["photos"][-1]
    check("the store serves the photo", s.web.get(f"/media/photos/{name}").status_code == 200)
    check("a non-image upload is refused",
          s.api.post(f"/admin/products/{product}/photos", files=[("files", ("x.jpg", b"not an image", "image/jpeg"))]).status_code == 400)
    cover = s.api.put(f"/admin/products/{product}/photos/{name}/cover")
    check("a photo can become the cover", cover.status_code == 200 and cover.json()["photos"][0] == name)
    removed = s.api.delete(f"/admin/products/{product}/photos/{name}")
    check("a photo can be removed", removed.status_code == 200 and removed.json()["photos"] == before)


def administration(order_number: str, product: str, stock_before: int, smoke_customer: tuple[str, int]) -> str:
    print("\nAdministrator portal")
    s = Shopper()
    check("administrator can sign in", s.sign_in(*ADMIN).status_code == 200 and s.api.get("/auth/me").json()["role"] == "ADMIN")
    dashboard = s.page("/admin")
    check("dashboard shows sales, active users, churn and categories",
          all(t in dashboard.text for t in ("Total sales", "Active users", "Overall churn rate", "Top-selling categories")))
    churn = wait_for_scoring(s)
    levels = {row["riskLevel"] for row in churn["rows"]["items"]}
    check("customers have churn risk scores", bool(levels & {"HIGH", "MEDIUM"}), levels)
    high = s.api.get("/admin/churn", params={"risk": "HIGH"}).json()["rows"]["items"]
    check("list filters to high risk", high and all(r["riskLevel"] == "HIGH" for r in high))
    check("churn page renders reasons", "risk-badge" in s.page("/admin/churn").text)

    # The alert goes to a seeded customer so Hodan stays untouched for the live demo. Anyone
    # offered in the last 30 days is skipped on purpose, so each run moves further down the list.
    # Some high-risk shoppers never ordered; the test wants one with an order history to show.
    target, campaign = None, None
    for row in (r for r in high if r["email"].startswith("customer") and not r["hasActiveOffer"]):
        if not s.api.get(f"/admin/customers/{row['userId']}").json()["recentOrders"]:
            continue
        campaign = s.api.post("/admin/churn/campaigns", json={"campaign": {"name": "Smoke win-back", "discountPercent": 20, "validDays": 7,
                                                                            "message": "We have missed you."}, "selected": [row["userId"]],
                                                               "allMatching": False, "search": row["email"]})
        if campaign.status_code == 200 and campaign.json()["sent"] == 1:
            target = row
            break
    check("retention alert can be sent", target is not None, campaign.text[:200] if campaign is not None else "no high-risk customer left to try")
    email = target["email"] if target else ""
    found = s.api.get("/admin/churn", params={"search": email}).json()["rows"]["items"] if target else []
    check("a customer can be found by email", len(found) == 1, found)
    customer_id = target["userId"] if target else 0
    check("campaign is recorded", any(c["name"] == "Smoke win-back" for c in s.api.get("/admin/churn").json()["campaigns"]))
    detail = s.api.get(f"/admin/customers/{customer_id}").json()
    check("customer detail shows risk, history and the offer", detail["risk"] and detail["recentOrders"] and detail["account"]["offers"])
    check("customer list sorts by risk", s.api.get("/admin/customers", params={"sort": "RISK"}).json()["items"][0]["riskLevel"] == "HIGH")
    check("customer pages render", "Churn risk" in s.page(f"/admin/customers/{customer_id}").text and "Customers" in s.page("/admin/customers").text)
    # Simulated shoppers are history for the AI, not accounts; only the demo accounts can sign in.
    other = Shopper()
    check("simulated shoppers cannot sign in", bool(email) and other.sign_in(email, CUSTOMER[1]).status_code == 401)
    other.close()
    # The customer side of an alert is checked with the account this run registered.
    mine = s.api.post("/admin/churn/campaigns", json={"campaign": {"name": "Smoke win-back", "discountPercent": 20, "validDays": 7,
                                                                    "message": "We have missed you."}, "selected": [smoke_customer[1]],
                                                       "allMatching": False})
    check("an alert can be sent to a chosen customer", mine.status_code == 200 and mine.json()["sent"] == 1, mine.text[:200])

    photo_round_trip(s, product)

    orders = s.api.get("/admin/orders", params={"search": order_number}).json()
    check("orders can be searched by number", orders["orders"]["items"] and orders["orders"]["items"][0]["orderNumber"] == order_number)
    check("orders page renders", order_number in s.page("/admin/orders", search=order_number).text)
    cancelled = s.api.patch(f"/admin/orders/{order_number}", json={"status": "CANCELLED"})
    check("administrator can cancel a confirmed order", cancelled.status_code == 200 and cancelled.json()["order"]["status"] == "CANCELLED")
    check("cancelled cash payment is voided", cancelled.json()["order"]["payment"]["status"] == "VOIDED")
    check("cancelling returns the stock", s.api.get(f"/catalog/products/{product}/stock").json()["stock"] == stock_before)
    again = s.api.patch(f"/admin/orders/{order_number}", json={"status": "DELIVERED"})
    check("a cancelled order cannot be delivered", again.status_code == 409)
    to_deliver = s.api.get("/admin/orders", params={"status": "CONFIRMED"}).json()["orders"]["items"]
    if to_deliver:
        delivered = s.api.patch(f"/admin/orders/{to_deliver[0]['orderNumber']}", json={"status": "DELIVERED"}).json()["order"]
        check("delivering an order settles its payment", delivered["status"] == "DELIVERED" and delivered["payment"]["status"] == "PAID")

    check("inventory lists products", s.api.get("/admin/products").json()["totalItems"] > 0)
    check("low-stock filter works", s.api.get("/admin/products", params={"lowStock": "true"}).status_code == 200)
    name = f"Smoke Stool {uuid.uuid4().hex[:6]}"
    form = {"name": name, "typeCode": "dining-chair", "artMain": "#C8A06E", "artAccent": "#8F6B42", "price": 99.5, "stock": 4, "lowStockThreshold": 2,
            "tags": "test item", "specs": "Width: 40 cm", "active": True}
    created = s.api.post("/admin/products", json=form)
    check("administrator can add a product", created.status_code == 201, created.text[:200])
    if created.status_code == 201:
        pid = created.json()["id"]
        check("administrator can set stock", s.api.put(f"/admin/products/{pid}/stock", json={"stock": 9}).json()["stock"] == 9)
        check("edit form loads", name in s.page(f"/admin/products/{pid}/edit").text)
        hidden = s.api.put(f"/admin/products/{pid}", json={**form, "price": 120, "stock": 9, "active": False})
        check("administrator can update and hide a product", hidden.status_code == 200 and hidden.json()["active"] is False)
        check("hidden product leaves the store", s.page(f"/product/{pid}").status_code == 404)
        # The shop hides products rather than deleting them, so the test removes its own product directly.
        with MongoClient(os.environ["MONGODB_URI"], serverSelectionTimeoutMS=5000) as mongo:
            mongo[os.environ["MONGODB_DATABASE"]].products.delete_one({"_id": pid})

    models = s.page("/admin/models")
    check("model health shows every required metric", all(t in shown(models) for t in ("Accuracy", "Precision", "Recall", "ROC-AUC", "Precision@5", "Healthy")))
    check("administrator has no shopping cart", s.api.get("/cart").status_code == 403)
    s.close()
    return smoke_customer[0]


def retention_alert(email: str) -> None:
    print("\nRetention alert reaches the customer")
    if not email:
        check("customer with an alert can sign in", False, "no alert was sent")
        return
    s = Shopper()
    check("customer with an alert can sign in", s.sign_in(email, "Smoke1234").status_code == 200)
    offer = s.api.get("/home").json()["offer"]
    check("discount alert appears on the home page", offer is not None and offer["discountPercent"] == 20 and "20% off, just for you" in shown(s.page("/")))
    code = offer["code"] if offer else None
    decor = s.api.get("/catalog/products", params={"category": "decor", "sort": "price_asc"}).json()["items"]
    product = next(item["id"] for item in decor if item["stock"] > 0)
    s.api.post("/cart/items", json={"productId": product, "quantity": 1})
    if code:
        summary = s.api.get("/checkout", params={"offer": code}).json()
        check("offer reduces the total at checkout", summary["appliedOffer"] and summary["discount"] > 0)
        placed = s.api.post("/checkout", json={"shipFullName": "Smoke Test", "shipPhone": "+252 61 0000000", "shipAddress": "2 Road",
                                               "shipCity": "Burao", "paymentMethod": "MOBILE_MONEY", "offerCode": code})
        check("order is placed with the offer", placed.status_code == 201, placed.text[:200])
        order = s.api.get(f"/orders/{placed.json()['orderNumber']}").json() if placed.status_code == 201 else {}
        check("order records the discount and a paid mobile-money payment", order.get("promoCode") == code and order["payment"]["status"] == "PAID")
        s.api.post("/cart/items", json={"productId": product, "quantity": 1})
        reuse = s.api.post("/checkout", json={"shipFullName": "Smoke Test", "shipPhone": "1", "shipAddress": "2 Road", "shipCity": "Burao",
                                              "paymentMethod": "CARD", "offerCode": code})
        check("an offer cannot be used twice", reuse.status_code == 409)
        s.api.delete(f"/cart/items/{product}")
    s.close()


def api_security() -> None:
    print("\nAPI sign-in tokens")
    with httpx.Client(base_url=API, timeout=10) as c:
        check("forged token is refused", c.get("/cart", headers={"Authorization": "Bearer abc.def.ghi"}).status_code == 401)
        check("unknown routes are denied", c.get("/internal/anything").status_code in (401, 403))
        check("interactive API docs are published", c.get("/docs").status_code == 200)


def ml_service() -> None:
    print("\nML service security and speed")
    check("health endpoint reports models loaded", httpx.get(ML + "/health").json()["models_loaded"] is True)
    payload = {"user_id": 2, "k": 12, "exclude_product_ids": [], "preferred_categories": []}
    check("signed request is accepted", signed_post("/get-recommendations", payload).status_code == 200)
    check("unsigned request is refused", ML_CLIENT.post("/get-recommendations", json=payload).status_code == 401)
    check("wrong secret is refused", signed_post("/get-recommendations", payload, secret="wrong").status_code == 401)
    check("replayed old request is refused", signed_post("/get-recommendations", payload, timestamp=int(time.time()) - 300).status_code == 401)
    churn = signed_post("/predict-churn", {"customer_ids": [2]})
    check("predict-churn returns a calibrated risk level", churn.status_code == 200 and churn.json()["predictions"][0]["risk_level"] in {"HIGH", "MEDIUM", "LOW"})

    timings = []
    for _ in range(100):
        started = time.perf_counter()
        signed_post("/get-recommendations", payload)
        timings.append((time.perf_counter() - started) * 1000)
    timings.sort()
    median, p95 = statistics.median(timings), timings[94]
    print(f"        Recommendation API over HTTP: median {median:.1f} ms, p95 {p95:.1f} ms")
    check("recommendation API p95 is under 200 ms", p95 < 200, f"p95 {p95:.1f} ms")

    s = Shopper()
    for path in ("/", "/catalog"):
        s.page(path)
        times = []
        for _ in range(20):
            started = time.perf_counter()
            s.page(path)
            times.append((time.perf_counter() - started) * 1000)
        times.sort()
        print(f"        {path}: median {statistics.median(times):.1f} ms, p95 {times[18]:.1f} ms")
        check(f"{path} p95 is under 800 ms", times[18] < 800)
    s.close()


def main() -> int:
    product = storefront()
    smoke_customer = registration()
    number, bought, stock_before = shopping(product)
    alerted = administration(number, bought, stock_before, smoke_customer)
    retention_alert(alerted)
    api_security()
    ml_service()
    print(f"\n{passed} checks passed, {len(failures)} failed.")
    for name in failures:
        print(f"  FAILED: {name}")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
