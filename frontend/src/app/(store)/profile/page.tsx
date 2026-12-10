import { ProfileForm } from "@/components/store/ProfileForm";
import { api, optional } from "@/lib/api";
import { date, label, money } from "@/lib/format";
import { requireCustomer } from "@/lib/session";
import type { Account, Category } from "@/lib/types";

export const metadata = { title: "Your profile" };

export default async function ProfilePage() {
  const user = await requireCustomer("/profile");
  const [account, categories] = await Promise.all([api<Account>("/account"), optional<Category[]>("/catalog/categories", { anonymous: true })]);
  // Opening this page counts as reading any new offers, which clears the badge in the header.
  await optional("/account/offers/seen", { method: "POST" });

  return (
    <div className="wrap page">
      <h1>Welcome, {user.firstName}</h1>
      <div className="stat-row">
        <div className="stat">
          <div className="label">Member for</div>
          <div className="value">{account.tenureLabel}</div>
        </div>
        <div className="stat">
          <div className="label">Devices registered</div>
          <div className="value">{account.devices.length}</div>
        </div>
        <div className="stat">
          <div className="label">Orders placed</div>
          <div className="value">{account.totalOrders}</div>
        </div>
        <div className="stat">
          <div className="label">Total spent</div>
          <div className="value">{money(account.totalSpent)}</div>
        </div>
      </div>

      <div className="two-col">
        <ProfileForm account={account} categories={categories ?? []} />
        <div className="stack">
          <section className="panel">
            <h2>Your offers</h2>
            {account.offers.length === 0 ? (
              <p className="muted small">Private discounts will appear here.</p>
            ) : (
              <ul className="device-list">
                {account.offers.map((o) => (
                  <li key={o.code}>
                    <div>
                      <strong>{o.discountPercent}% off</strong>
                      <div className="small muted">{o.code}</div>
                      <div className="small muted">Expires {date(o.expiresAt)}</div>
                    </div>
                    <span className={`status-pill ${o.status}`}>{label(o.status)}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>
          <section className="panel">
            <h2>Your devices</h2>
            {account.devices.length === 0 && <p className="muted small">Devices appear after you sign in.</p>}
            <ul className="device-list">
              {account.devices.map((d, index) => (
                <li key={index}>
                  <span>
                    {d.deviceType}, {d.browser} on {d.os}
                  </span>
                  <span className="muted small">{date(d.lastSeenAt)}</span>
                </li>
              ))}
            </ul>
          </section>
        </div>
      </div>
    </div>
  );
}
