import pandas as pd

from ml.data_cleaning import clean_customers, clean_orders, clean_reviews, clean_sessions


def test_customers_are_normalised_and_deduplicated():
    frame = pd.DataFrame({
        "user_id": [1, 1, 2, 3],
        "registered_at": ["2025-01-01", "2025-01-01", "2025-02-01", "not a date"],
        "gender": [" female ", "female", None, "Male"],
        "date_of_birth": ["1990-01-01", "1990-01-01", "garbage", None],
        "marital_status": ["MARRIED", "MARRIED", "complicated", None],
        "city": [" hargeisa", " hargeisa", "", None],
        "n_preferred_categories": [1, 1, None, 2],
    })
    cleaned = clean_customers(frame)
    assert cleaned["user_id"].tolist() == [1, 2]  # Duplicate and undated rows are gone.
    assert cleaned["gender"].tolist() == ["Female", "Unknown"]
    assert cleaned["marital_status"].tolist() == ["Married", "Unknown"]
    assert cleaned["city"].tolist() == ["Hargeisa", "Unknown"]
    assert pd.isna(cleaned.loc[1, "date_of_birth"])
    assert cleaned.loc[1, "n_preferred_categories"] == 0


def test_invalid_orders_are_removed():
    frame = pd.DataFrame({
        "order_id": [1, 2, 3, 3], "user_id": [1, 1, 1, 1],
        "placed_at": ["2026-01-01", "bad", "2026-01-03", "2026-01-03"],
        "subtotal": [10, 10, 10, 10], "discount_amount": [-5, 0, None, None], "total": [10, 10, 0, 0], "promo_code": [None] * 4,
    })
    cleaned = clean_orders(frame)
    assert cleaned["order_id"].tolist() == [1]
    assert cleaned.loc[0, "discount_amount"] == 0


def test_session_counts_are_never_negative():
    frame = pd.DataFrame({"user_id": [1, None], "session_id": ["a", "b"], "start": ["2026-01-01", "2026-01-02"], "views": [-2, 1], "cart_adds": [None, 1], "purchases": [1, 1], "searches": [0, 0]})
    cleaned = clean_sessions(frame)
    assert len(cleaned) == 1
    assert cleaned.loc[0, "views"] == 0 and cleaned.loc[0, "cart_adds"] == 0


def test_ratings_outside_one_to_five_are_dropped():
    frame = pd.DataFrame({"user_id": [1, 1, 1], "rating": [0, 3, 9], "created_at": ["2026-01-01"] * 3})
    assert clean_reviews(frame)["rating"].tolist() == [3]
