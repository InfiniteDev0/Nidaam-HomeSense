import Link from "next/link";
import { AdminHead, RiskBadge } from "@/components/admin/Bits";
import { SelectAll } from "@/components/admin/SelectAll";
import { Pagination, withPage } from "@/components/Pagination";
import { SubmitButton } from "@/components/SubmitButton";
import { launchCampaign, saveAutomation, scoreNow } from "@/lib/actions/admin";
import { api } from "@/lib/api";
import { date, dateTime, label, number } from "@/lib/format";
import type { ChurnScreen, RiskLevel } from "@/lib/types";

export const metadata = { title: "Customer churn" };

type Params = { risk?: string; minPercent?: string; search?: string; activeOnly?: string; page?: string };

export default async function ChurnPage({ searchParams }: { searchParams: Promise<Params> }) {
  const params = await searchParams;
  const risk = (["HIGH", "MEDIUM", "LOW"] as const).find((r) => r === params.risk);
  const activeOnly = params.activeOnly === "true";
  const screen = await api<ChurnScreen>("/admin/churn", {
    query: { risk, minPercent: params.minPercent, search: params.search, activeOnly, page: Number(params.page) || 0 },
  });
  const { rows, run, settings } = screen;
  const tab = (level: RiskLevel | undefined) => (risk === level ? "active" : undefined);

  return (
    <>
      <AdminHead title="Customer churn" note={run ? `Scored ${dateTime(run.finishedAt)} with ${run.modelVersion}` : "No scoring run has finished yet."}>
        <form action={scoreNow}>
          <SubmitButton disabled={screen.scoringRunning} busyText="Starting…">
            {screen.scoringRunning ? "Scoring in progress" : "Score customers now"}
          </SubmitButton>
        </form>
      </AdminHead>

      {run && (
        <div className="risk-tabs" role="group" aria-label="Filter by risk">
          <Link href="/admin/churn" className={tab(undefined)}>
            <b>{number(run.customersScored)}</b> All
          </Link>
          <Link href="/admin/churn?risk=HIGH" className={tab("HIGH")}>
            <i className="dot risk-high" aria-hidden="true" />
            <b>{number(run.highCount)}</b> High
          </Link>
          <Link href="/admin/churn?risk=MEDIUM" className={tab("MEDIUM")}>
            <i className="dot risk-medium" aria-hidden="true" />
            <b>{number(run.mediumCount)}</b> Medium
          </Link>
          <Link href="/admin/churn?risk=LOW" className={tab("LOW")}>
            <i className="dot risk-low" aria-hidden="true" />
            <b>{number(run.lowCount)}</b> Low
          </Link>
        </div>
      )}

      <form className="filter-row" action="/admin/churn">
        {risk && <input type="hidden" name="risk" value={risk} />}
        <div className="field">
          <label htmlFor="search">Customer</label>
          <input id="search" type="search" name="search" placeholder="Name or email" defaultValue={params.search} />
        </div>
        <div className="field">
          <label htmlFor="minPercent">Minimum risk %</label>
          <input id="minPercent" type="number" min={0} max={100} name="minPercent" defaultValue={params.minPercent} />
        </div>
        <label className="check">
          <input type="checkbox" name="activeOnly" value="true" defaultChecked={activeOnly} /> Visited in the last 90 days
        </label>
        <button className="btn secondary small" type="submit">
          Apply
        </button>
        <Link className="small" href="/admin/churn">
          Clear
        </Link>
      </form>

      <form action={launchCampaign}>
        {risk && <input type="hidden" name="risk" value={risk} />}
        {params.minPercent && <input type="hidden" name="minPercent" value={params.minPercent} />}
        {params.search && <input type="hidden" name="search" value={params.search} />}
        {activeOnly && <input type="hidden" name="activeOnly" value="true" />}

        <section className="panel table-scroll">
          <table className="data">
            <thead>
              <tr>
                <th>
                  <SelectAll />
                </th>
                <th>Customer</th>
                <th>Risk</th>
                <th className="num">Probability</th>
                <th>Why</th>
                <th className="num">Days inactive</th>
                <th>Offer</th>
              </tr>
            </thead>
            <tbody>
              {rows.items.map((c) => (
                <tr key={c.userId}>
                  <td>
                    <label className="sr-only" htmlFor={`c${c.userId}`}>
                      Select {c.fullName}
                    </label>
                    <input id={`c${c.userId}`} type="checkbox" name="selected" value={c.userId} data-row-check />
                  </td>
                  <td>
                    <Link className="row-link" href={`/admin/customers/${c.userId}`}>
                      <strong>{c.fullName}</strong>
                    </Link>
                    <div className="small muted">{c.email}</div>
                  </td>
                  <td>
                    <RiskBadge level={c.riskLevel} />
                  </td>
                  <td className="num">{c.probabilityPercent}%</td>
                  <td>
                    <ul className="reasons">
                      {c.factors.map((f) => (
                        <li key={f.label}>{f.label}</li>
                      ))}
                    </ul>
                  </td>
                  <td className="num">{c.daysInactive}</td>
                  <td>{c.hasActiveOffer ? <span className="status-pill ACTIVE">Active</span> : <span className="muted small">None</span>}</td>
                </tr>
              ))}
              {rows.items.length === 0 && (
                <tr>
                  <td colSpan={7} className="muted">
                    No customers match these filters.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
          <Pagination page={rows.page} totalPages={rows.totalPages} href={(p) => `/admin/churn${withPage(params, p)}`} />
        </section>

        <section className="panel campaign">
          <h2>Send a discount alert</h2>
          <p className="muted small">
            Customers see the alert on the site and can apply the code at checkout. Anyone who received an offer in the last {settings.cooldownDays} days is
            skipped.
          </p>
          <fieldset className="field">
            <legend className="field-label">Send to</legend>
            <label className="check">
              <input type="radio" name="allMatching" value="false" defaultChecked /> Customers ticked above
            </label>
            <label className="check">
              <input type="radio" name="allMatching" value="true" /> <span>Everyone matching these filters ({number(rows.totalItems)})</span>
            </label>
          </fieldset>
          <div className="form-grid">
            <div className="field">
              <label htmlFor="name">Campaign name</label>
              <input id="name" name="name" type="text" placeholder="Spring win-back" maxLength={120} required />
            </div>
            <div className="form-grid inner">
              <div className="field">
                <label htmlFor="discountPercent">Discount %</label>
                <input id="discountPercent" name="discountPercent" type="number" min={1} max={60} defaultValue={10} required />
              </div>
              <div className="field">
                <label htmlFor="validDays">Valid for (days)</label>
                <input id="validDays" name="validDays" type="number" min={1} max={90} defaultValue={14} required />
              </div>
            </div>
            <div className="field full">
              <label htmlFor="message">Message to the customer</label>
              <textarea id="message" name="message" maxLength={400} required defaultValue="We have missed you. Here is a little something for your next piece." />
            </div>
          </div>
          <SubmitButton busyText="Sending…">Send alert</SubmitButton>
        </section>
      </form>

      <section className="panel">
        <h2>Automated retention</h2>
        <p className="muted small">
          When this is on, customers flagged by each scoring run, including the nightly run at 02:30, automatically receive a discount alert. It is off until you turn
          it on.
        </p>
        <form className="automation" action={saveAutomation}>
          <label className="check">
            <input type="checkbox" name="enabled" value="true" defaultChecked={settings.enabled} /> Automation on
          </label>
          <div className="field">
            <label htmlFor="highDiscount">High-risk discount %</label>
            <input id="highDiscount" type="number" name="highDiscount" min={0} max={60} defaultValue={settings.highDiscount} />
          </div>
          <div className="field">
            <label htmlFor="mediumDiscount">Medium-risk discount % (0 is off)</label>
            <input id="mediumDiscount" type="number" name="mediumDiscount" min={0} max={60} defaultValue={settings.mediumDiscount} />
          </div>
          <div className="field">
            <label htmlFor="autoValid">Valid for (days)</label>
            <input id="autoValid" type="number" name="validDays" min={1} max={90} defaultValue={settings.validDays} />
          </div>
          <div className="field">
            <label htmlFor="cooldownDays">Minimum days between offers</label>
            <input id="cooldownDays" type="number" name="cooldownDays" min={1} max={365} defaultValue={settings.cooldownDays} />
          </div>
          <SubmitButton className="btn secondary small">Save automation</SubmitButton>
        </form>
      </section>

      <div className="chart-grid">
        <section className="panel table-scroll">
          <h2>Recent campaigns</h2>
          <table className="data">
            <thead>
              <tr>
                <th>Campaign</th>
                <th>Trigger</th>
                <th className="num">Discount</th>
                <th className="num">Sent</th>
                <th className="num">Redeemed</th>
                <th>Date</th>
              </tr>
            </thead>
            <tbody>
              {screen.campaigns.map((c) => (
                <tr key={c.id}>
                  <td>{c.name}</td>
                  <td>{label(c.triggerType)}</td>
                  <td className="num">{c.discountPercent}%</td>
                  <td className="num">{number(c.recipients)}</td>
                  <td className="num">
                    {c.redeemed} ({c.redemptionPercent}%)
                  </td>
                  <td className="nowrap">{date(c.createdAt)}</td>
                </tr>
              ))}
              {screen.campaigns.length === 0 && (
                <tr>
                  <td colSpan={6} className="muted">
                    No campaigns yet.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </section>
        <section className="panel table-scroll">
          <h2>Scoring runs</h2>
          <table className="data">
            <thead>
              <tr>
                <th>Started</th>
                <th>Trigger</th>
                <th>Status</th>
                <th className="num">Scored</th>
                <th className="num">High</th>
                <th className="num">Offers</th>
              </tr>
            </thead>
            <tbody>
              {screen.recentRuns.map((r) => (
                <tr key={r.id}>
                  <td className="nowrap">{dateTime(r.startedAt)}</td>
                  <td>{label(r.triggeredBy)}</td>
                  <td title={r.errorMessage ?? undefined}>{label(r.status)}</td>
                  <td className="num">{number(r.customersScored)}</td>
                  <td className="num">{number(r.highCount)}</td>
                  <td className="num">{number(r.offersCreated)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      </div>
    </>
  );
}
