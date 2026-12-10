import Link from "next/link";
import { AdminHead, RiskBadge } from "@/components/admin/Bits";
import { Pagination, withPage } from "@/components/Pagination";
import { api } from "@/lib/api";
import { date, money, number } from "@/lib/format";
import type { AdminCustomerRow, Page } from "@/lib/types";

export const metadata = { title: "Customers" };

type Params = { search?: string; risk?: string; sort?: string; page?: string };

export default async function CustomersPage({ searchParams }: { searchParams: Promise<Params> }) {
  const params = await searchParams;
  const risk = (["HIGH", "MEDIUM", "LOW"] as const).find((r) => r === params.risk);
  const sort = (["RECENT", "SPEND", "RISK"] as const).find((s) => s === params.sort);
  const customers = await api<Page<AdminCustomerRow>>("/admin/customers", { query: { search: params.search, risk, sort, page: Number(params.page) || 0 } });

  return (
    <>
      <AdminHead title="Customers" note={`${number(customers.totalItems)} customers`} />

      <form className="filter-row" action="/admin/customers">
        <div className="field">
          <label htmlFor="search">Customer</label>
          <input id="search" type="search" name="search" placeholder="Name or email" defaultValue={params.search} />
        </div>
        <div className="field">
          <label htmlFor="risk">Churn risk</label>
          <select id="risk" name="risk" defaultValue={risk ?? ""}>
            <option value="">Any</option>
            <option value="HIGH">High</option>
            <option value="MEDIUM">Medium</option>
            <option value="LOW">Low</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="sort">Sort by</label>
          <select id="sort" name="sort" defaultValue={sort ?? "RECENT"}>
            <option value="RECENT">Newest members</option>
            <option value="SPEND">Total spent</option>
            <option value="RISK">Churn risk</option>
          </select>
        </div>
        <button className="btn secondary small" type="submit">
          Apply
        </button>
        <Link className="small" href="/admin/customers">
          Clear
        </Link>
      </form>

      <section className="panel table-scroll">
        <table className="data">
          <thead>
            <tr>
              <th>Customer</th>
              <th>Member since</th>
              <th className="num">Orders</th>
              <th className="num">Total spent</th>
              <th>Last order</th>
              <th>Risk</th>
            </tr>
          </thead>
          <tbody>
            {customers.items.map((c) => (
              <tr key={c.id}>
                <td>
                  <Link className="row-link" href={`/admin/customers/${c.id}`}>
                    <strong>{c.fullName}</strong>
                  </Link>
                  <div className="small muted">{c.email}</div>
                </td>
                <td className="nowrap">{date(c.memberSince)}</td>
                <td className="num">{number(c.totalOrders)}</td>
                <td className="num">{money(c.totalSpent)}</td>
                <td className="nowrap">{c.lastOrderAt ? date(c.lastOrderAt) : <span className="muted">Never</span>}</td>
                <td>
                  {c.riskLevel ? (
                    <>
                      <RiskBadge level={c.riskLevel} /> <span className="small muted">{c.riskPercent}%</span>
                    </>
                  ) : (
                    <span className="muted small">Not scored</span>
                  )}
                </td>
              </tr>
            ))}
            {customers.items.length === 0 && (
              <tr>
                <td colSpan={6} className="muted">
                  No customers match.
                </td>
              </tr>
            )}
          </tbody>
        </table>
        <Pagination page={customers.page} totalPages={customers.totalPages} href={(p) => `/admin/customers${withPage(params, p)}`} />
      </section>
    </>
  );
}
