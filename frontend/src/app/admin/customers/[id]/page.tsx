import Link from "next/link";
import { notFound } from "next/navigation";
import { AdminHead, RiskBadge } from "@/components/admin/Bits";
import { ApiError, api } from "@/lib/api";
import { date, dateTime, label, money } from "@/lib/format";
import type { AdminCustomer, Category } from "@/lib/types";

export const metadata = { title: "Customer" };

const METER: Record<string, string> = { HIGH: "var(--critical)", MEDIUM: "var(--warning)", LOW: "var(--good)" };

/** "Desktop (Chrome, Windows) x2; Mobile (Safari, iOS)": identical devices are counted, not repeated. */
function deviceSummary(devices: AdminCustomer["account"]["devices"]) {
  const counts = new Map<string, number>();
  for (const d of devices) {
    const name = `${d.deviceType} (${d.browser}, ${d.os})`;
    counts.set(name, (counts.get(name) ?? 0) + 1);
  }
  return [...counts].map(([name, n]) => (n > 1 ? `${name} x${n}` : name)).join("; ");
}

export default async function CustomerPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  let data: AdminCustomer;
  try {
    data = await api<AdminCustomer>(`/admin/customers/${encodeURIComponent(id)}`);
  } catch (error) {
    if (error instanceof ApiError && (error.status === 404 || error.status === 400)) notFound();
    throw error;
  }
  const categories = await api<Category[]>("/catalog/categories", { anonymous: true });
  const { account: a, risk } = data;
  const rooms = a.preferredCategories.map((c) => categories.find((x) => x.id === c)?.name ?? c);

  return (
    <>
      <AdminHead title={a.fullName} note={a.email}>
        <Link href="/admin/customers">Back to customers</Link>
      </AdminHead>

      <div className="tiles">
        <div className="tile">
          <div className="tile-label">Member for</div>
          <div className="tile-value">{a.tenureLabel}</div>
          <div className="tile-note">Since {date(a.memberSince)}</div>
        </div>
        <div className="tile">
          <div className="tile-label">Orders</div>
          <div className="tile-value">{a.totalOrders}</div>
          <div className="tile-note">{a.lastOrderAt ? `Last on ${date(a.lastOrderAt)}` : "No orders yet"}</div>
        </div>
        <div className="tile">
          <div className="tile-label">Total spent</div>
          <div className="tile-value">{money(a.totalSpent)}</div>
          <div className="tile-note">{money(a.averageOrderValue)} average order</div>
        </div>
        <div className="tile">
          <div className="tile-label">Right now</div>
          <div className="tile-value">{data.cartItems}</div>
          <div className="tile-note">
            in the cart, {data.wishlistItems} saved for later
          </div>
        </div>
      </div>

      <div className="chart-grid">
        <section className="panel">
          <h2>Churn risk</h2>
          {risk ? (
            <>
              <p style={{ marginTop: 10 }}>
                <RiskBadge level={risk.level} /> <span className="muted">{risk.percent}% chance of leaving</span>
              </p>
              <div className="risk-meter" aria-hidden="true">
                <span style={{ width: `${risk.percent}%`, background: METER[risk.level] }} />
              </div>
              <p className="small muted">
                Scored {dateTime(risk.scoredAt)}. Last visit {risk.daysInactive} days before that.
              </p>
              {risk.factors.length > 0 && (
                <>
                  <h3 className="subhead">Why</h3>
                  <ul className="reasons">
                    {risk.factors.map((f) => (
                      <li key={f.label}>{f.label}</li>
                    ))}
                  </ul>
                </>
              )}
              <p style={{ marginTop: 14 }}>
                <Link className="btn secondary small" href={`/admin/churn?search=${encodeURIComponent(a.email)}`}>
                  Send a discount alert
                </Link>
              </p>
            </>
          ) : (
            <p className="muted">This customer has not been scored yet.</p>
          )}
        </section>

        <section className="panel">
          <h2>Profile</h2>
          <br />
          <dl className="detail-list">
            <dt>Gender</dt>
            <dd>{a.gender ?? "Not given"}</dd>
            <dt>Age</dt>
            <dd>{a.age ?? "Not given"}</dd>
            <dt>Marital status</dt>
            <dd>{a.maritalStatus ?? "Not given"}</dd>
            <dt>City</dt>
            <dd>{a.city ?? "Not given"}</dd>
            <dt>Phone</dt>
            <dd>{a.phone ?? "Not given"}</dd>
            <dt>Shopping for</dt>
            <dd>{rooms.length ? rooms.join(", ") : "No rooms chosen"}</dd>
            <dt>Devices</dt>
            <dd>
              {a.devices.length === 0 ? "None recorded" : deviceSummary(a.devices)}
            </dd>
          </dl>
        </section>

        <section className="panel table-scroll">
          <h2>Recent orders</h2>
          <table className="data">
            <thead>
              <tr>
                <th>Order</th>
                <th>Date</th>
                <th>Status</th>
                <th className="num">Total</th>
              </tr>
            </thead>
            <tbody>
              {data.recentOrders.map((o) => (
                <tr key={o.orderNumber}>
                  <td className="nowrap">
                    <Link href={`/admin/orders/${o.orderNumber}`}>{o.orderNumber}</Link>
                  </td>
                  <td>{date(o.placedAt)}</td>
                  <td>
                    <span className={`status-pill ${o.status}`}>{label(o.status)}</span>
                  </td>
                  <td className="num">{money(o.total)}</td>
                </tr>
              ))}
              {data.recentOrders.length === 0 && (
                <tr>
                  <td colSpan={4} className="muted">
                    No orders yet.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </section>

        <section className="panel">
          <h2>Offers</h2>
          {a.offers.length === 0 ? (
            <p className="muted small">No offers sent.</p>
          ) : (
            <ul className="device-list">
              {a.offers.map((o) => (
                <li key={o.code}>
                  <div>
                    <strong>{o.discountPercent}% off</strong>
                    <div className="small muted">
                      {o.code}, sent {date(o.createdAt)}
                    </div>
                  </div>
                  <span className={`status-pill ${o.status}`}>{label(o.status)}</span>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </>
  );
}
