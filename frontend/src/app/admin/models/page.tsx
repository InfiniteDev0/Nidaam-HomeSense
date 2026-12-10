import { AdminHead, TableView } from "@/components/admin/Bits";
import { BarList, RocCurve } from "@/components/admin/Charts";
import { RetrainButton } from "@/components/admin/RetrainButton";
import { api } from "@/lib/api";
import { dateTime, decimal, duration, fraction, label, number } from "@/lib/format";
import type { ServiceStatus } from "@/lib/types";

export const metadata = { title: "Model health" };

type Candidate = { name: string; cv_roc_auc?: number; cv_std?: number; precision_at_k?: number; recall_at_k?: number; hit_rate_at_k?: number; ndcg_at_k?: number };
type Metrics = {
  churn: {
    model_version: string;
    algorithm: string;
    accuracy: number;
    precision: number;
    recall: number;
    roc_auc: number;
    pr_auc?: number;
    brier?: number;
    test_rows: number;
    test_snapshot: string;
    test_churn_rate: number;
    horizon_days: number;
    threshold: number;
    confusion_matrix: { tn: number; fp: number; fn: number; tp: number };
    roc_curve: [number, number][];
    feature_importance: { label: string; importance: number }[];
    candidates: Candidate[];
    band_outcomes: { band: string; customers: number; observed_churn_rate: number }[];
  };
  recommender: {
    model_version: string;
    algorithm: string;
    k: number;
    n_items: number;
    n_interactions: number;
    users_evaluated: number;
    test_days: number;
    precision_at_k: number;
    recall_at_k: number;
    hit_rate_at_k: number;
    ndcg_at_k: number;
    catalog_coverage: number;
    lift_over_popularity: number;
    candidates: Candidate[];
  };
  history: { trained_at: string; algorithm: string; roc_auc: number; precision_at_k: number }[];
};

function heat(value: number, max: number) {
  const alpha = 0.1 + 0.75 * (value / (max || 1));
  return { backgroundColor: `rgba(42, 120, 214, ${alpha.toFixed(2)})`, color: alpha > 0.5 ? "#fff" : "var(--ink)" };
}

export default async function ModelsPage() {
  const { status, metrics } = await api<{ status: ServiceStatus; metrics: Metrics | null }>("/admin/models");
  const healthy = status.reachable && status.modelsLoaded;
  const churn = metrics?.churn;
  const reco = metrics?.recommender;
  const cm = churn?.confusion_matrix;
  const cmMax = cm ? Math.max(cm.tn, cm.fp, cm.fn, cm.tp) : 1;

  return (
    <>
      <AdminHead title="Model health" note="Evaluated on held-out time periods that the models never trained on.">
        <RetrainButton disabled={!status.reachable} />
      </AdminHead>

      <div className="tiles">
        <div className="tile">
          <div className="tile-label">ML service</div>
          <div className="tile-value status-value">
            <span className={`risk-badge ${healthy ? "LOW" : "HIGH"}`}>
              <i aria-hidden="true">{healthy ? "●" : "▲"}</i>
              <span>{!status.reachable ? "Unreachable" : healthy ? "Healthy" : "Models missing"}</span>
            </span>
          </div>
          <div className="tile-note">{status.reachable ? `Up for ${duration(status.uptimeSeconds)}` : "The store is showing best sellers until it returns."}</div>
        </div>
        <div className="tile">
          <div className="tile-label">Internal API round trip</div>
          <div className="tile-value">{status.reachable ? `${status.latencyMillis} ms` : "n/a"}</div>
          <div className="tile-note">Measured when this page loaded</div>
        </div>
        <div className="tile">
          <div className="tile-label">Churn model version</div>
          <div className="tile-value version">{churn?.model_version ?? "n/a"}</div>
          {churn && <div className="tile-note">{churn.algorithm}</div>}
        </div>
        <div className="tile">
          <div className="tile-label">Recommender version</div>
          <div className="tile-value version">{reco?.model_version ?? "n/a"}</div>
          {reco && (
            <div className="tile-note">
              {number(reco.n_items)} products, {number(reco.n_interactions)} interactions
            </div>
          )}
        </div>
      </div>

      {!metrics || !churn || !reco || !cm ? (
        <p className="flash error">Model metrics are unavailable. Start the ML service, or run the training pipeline.</p>
      ) : (
        <>
          <p className="notice">
            These results come from the store&apos;s simulated customer data, so they show how the pipeline performs on that simulation. Real customer behaviour will
            produce different numbers.
          </p>

          <h2 className="group-title">Churn prediction</h2>
          <div className="tiles">
            <div className="tile">
              <div className="tile-label">Accuracy</div>
              <div className="tile-value">{fraction(churn.accuracy)}</div>
            </div>
            <div className="tile">
              <div className="tile-label">Precision</div>
              <div className="tile-value">{fraction(churn.precision)}</div>
            </div>
            <div className="tile">
              <div className="tile-label">Recall</div>
              <div className="tile-value">{fraction(churn.recall)}</div>
            </div>
            <div className="tile">
              <div className="tile-label">ROC-AUC</div>
              <div className="tile-value">{decimal(churn.roc_auc)}</div>
              {churn.pr_auc != null && <div className="tile-note">PR-AUC {decimal(churn.pr_auc)}, Brier {decimal(churn.brier)}</div>}
            </div>
          </div>
          <p className="muted small">
            Tested on {number(churn.test_rows)} customers active on {churn.test_snapshot}, of whom {fraction(churn.test_churn_rate)} churned in the following{" "}
            {churn.horizon_days} days. Churn is predicted at a probability of {churn.threshold} or higher.
          </p>

          <div className="chart-grid">
            <section className="chart-card">
              <h2>ROC curve</h2>
              <p className="muted small">Line above the diagonal means better than chance</p>
              <RocCurve curve={churn.roc_curve} auc={churn.roc_auc} />
            </section>
            <section className="chart-card">
              <h2>Confusion matrix</h2>
              <p className="muted small">Customers in the test period</p>
              <table className="confusion">
                <thead>
                  <tr>
                    <td />
                    <th scope="col">Predicted stays</th>
                    <th scope="col">Predicted churns</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <th scope="row">Actually stayed</th>
                    <td data-heat style={heat(cm.tn, cmMax)}>
                      <b>{number(cm.tn)}</b>
                      <small>correct</small>
                    </td>
                    <td data-heat style={heat(cm.fp, cmMax)}>
                      <b>{number(cm.fp)}</b>
                      <small>false alarm</small>
                    </td>
                  </tr>
                  <tr>
                    <th scope="row">Actually churned</th>
                    <td data-heat style={heat(cm.fn, cmMax)}>
                      <b>{number(cm.fn)}</b>
                      <small>missed</small>
                    </td>
                    <td data-heat style={heat(cm.tp, cmMax)}>
                      <b>{number(cm.tp)}</b>
                      <small>correct</small>
                    </td>
                  </tr>
                </tbody>
              </table>
              <h3 className="subhead">Do the risk bands hold up?</h3>
              <table className="data">
                <thead>
                  <tr>
                    <th>Band</th>
                    <th className="num">Customers</th>
                    <th className="num">Actually churned</th>
                  </tr>
                </thead>
                <tbody>
                  {churn.band_outcomes.map((b) => (
                    <tr key={b.band}>
                      <td>{label(b.band)}</td>
                      <td className="num">{number(b.customers)}</td>
                      <td className="num">{fraction(b.observed_churn_rate)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </section>
            <section className="chart-card">
              <h2>What drives churn predictions</h2>
              <p className="muted small">Drop in ROC-AUC when a feature is shuffled</p>
              <BarList
                format="decimal"
                items={churn.feature_importance
                  .filter((f) => f.importance > 0)
                  .slice(0, 10)
                  .map((f) => ({ label: f.label, value: f.importance }))}
              />
              <TableView head={[{ text: "Feature" }, { text: "Importance", num: true }]} rows={churn.feature_importance.map((f) => [f.label, decimal(f.importance)])} />
            </section>
            <section className="chart-card">
              <h2>Algorithms compared</h2>
              <p className="muted small">5-fold cross-validation on the training periods</p>
              <table className="data">
                <thead>
                  <tr>
                    <th>Algorithm</th>
                    <th className="num">Mean ROC-AUC</th>
                    <th className="num">Std. dev.</th>
                  </tr>
                </thead>
                <tbody>
                  {churn.candidates.map((c) => (
                    <tr key={c.name}>
                      <td>{c.name}</td>
                      <td className="num">{decimal(c.cv_roc_auc)}</td>
                      <td className="num">{decimal(c.cv_std)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </section>
          </div>

          <h2 className="group-title">Recommendations</h2>
          <div className="tiles">
            <div className="tile">
              <div className="tile-label">Precision@{reco.k}</div>
              <div className="tile-value">{fraction(reco.precision_at_k)}</div>
              <div className="tile-note">{reco.lift_over_popularity}× the popularity baseline</div>
            </div>
            <div className="tile">
              <div className="tile-label">Recall@{reco.k}</div>
              <div className="tile-value">{fraction(reco.recall_at_k)}</div>
            </div>
            <div className="tile">
              <div className="tile-label">Hit rate@{reco.k}</div>
              <div className="tile-value">{fraction(reco.hit_rate_at_k)}</div>
            </div>
            <div className="tile">
              <div className="tile-label">NDCG@{reco.k}</div>
              <div className="tile-value">{decimal(reco.ndcg_at_k)}</div>
            </div>
          </div>
          <p className="muted small">
            Tested on {number(reco.users_evaluated)} customers over the final {reco.test_days} days. A recommendation counts when the customer later added that item to
            their cart or bought it. Catalogue coverage: {fraction(reco.catalog_coverage)}.
          </p>

          <div className="chart-grid">
            <section className="chart-card">
              <h2>Precision@{reco.k} by approach</h2>
              <p className="muted small">{reco.algorithm}</p>
              <BarList
                format="percent"
                items={reco.candidates.map((c) => ({ label: c.name, value: c.precision_at_k ?? 0, muted: !c.name.includes("deployed") }))}
              />
              <TableView
                head={[{ text: "Approach" }, { text: "Precision", num: true }, { text: "Recall", num: true }, { text: "Hit rate", num: true }, { text: "NDCG", num: true }]}
                rows={reco.candidates.map((c) => [c.name, fraction(c.precision_at_k), fraction(c.recall_at_k), fraction(c.hit_rate_at_k), decimal(c.ndcg_at_k)])}
              />
            </section>
            <section className="chart-card table-scroll">
              <h2>Training history</h2>
              <p className="muted small">Most recent runs first</p>
              <table className="data">
                <thead>
                  <tr>
                    <th>Trained</th>
                    <th>Churn model</th>
                    <th className="num">ROC-AUC</th>
                    <th className="num">Precision@K</th>
                  </tr>
                </thead>
                <tbody>
                  {metrics.history.map((h) => (
                    <tr key={h.trained_at}>
                      <td>{dateTime(h.trained_at)}</td>
                      <td>{h.algorithm}</td>
                      <td className="num">{decimal(h.roc_auc)}</td>
                      <td className="num">{fraction(h.precision_at_k)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </section>
          </div>
        </>
      )}
    </>
  );
}
