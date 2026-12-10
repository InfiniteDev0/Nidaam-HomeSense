import numpy as np
import pandas as pd

from ml.explain import explain_batch


class ScriptedModel:
    """Risk falls by a fixed amount when a feature is reset to the retained-customer value."""

    def __init__(self, base, effects, reference):
        self.base, self.effects, self.reference = base, effects, reference

    def predict_proba(self, frame):
        risk = np.full(len(frame), self.base, dtype=float)
        for feature, effect in self.effects.items():
            risk -= effect * (frame[feature].to_numpy() == self.reference[feature])
        return np.column_stack([1 - risk, risk])


REFERENCE = {"days_since_last_session": 5.0, "sessions_30d": 4.0, "views_30d": 12.0, "avg_rating_given": 4.5}


def explain(row, effects, base=0.8):
    frame = pd.DataFrame([row])
    return explain_batch(ScriptedModel(base, effects, REFERENCE), frame, REFERENCE, np.array([base]), list(REFERENCE))[0]


def test_strongest_reason_comes_first():
    row = {"days_since_last_session": 80.0, "sessions_30d": 1.0, "views_30d": 2.0, "avg_rating_given": 2.0}
    reasons = explain(row, {"days_since_last_session": 0.3, "avg_rating_given": 0.05})
    assert [r["label"] for r in reasons] == ["No visit for 80 days", "Average review score of 2.0"]
    assert reasons[0]["impact"] > reasons[1]["impact"]


def test_zero_activity_lines_are_not_repeated_when_there_was_no_visit():
    row = {"days_since_last_session": 90.0, "sessions_30d": 0.0, "views_30d": 0.0, "avg_rating_given": 2.0}
    reasons = explain(row, {"days_since_last_session": 0.3, "sessions_30d": 0.2, "views_30d": 0.15, "avg_rating_given": 0.05})
    assert [r["label"] for r in reasons] == ["No visit for 90 days", "Average review score of 2.0"]


def test_factors_that_do_not_raise_risk_are_ignored():
    row = {"days_since_last_session": 1.0, "sessions_30d": 6.0, "views_30d": 20.0, "avg_rating_given": 5.0}
    assert explain(row, {"days_since_last_session": -0.1}) == []


def test_missing_values_are_skipped():
    row = {"days_since_last_session": 40.0, "sessions_30d": 1.0, "views_30d": 2.0, "avg_rating_given": np.nan}
    reasons = explain(row, {"avg_rating_given": 0.2, "days_since_last_session": 0.1})
    assert [r["label"] for r in reasons] == ["No visit for 40 days"]
