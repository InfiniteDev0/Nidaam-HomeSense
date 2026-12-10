import Link from "next/link";
import { AdminHead } from "@/components/admin/Bits";
import { Pagination, withPage } from "@/components/Pagination";
import { api } from "@/lib/api";
import { dateTime, label, money, number } from "@/lib/format";
import type { AdminOrders, OrderStatus } from "@/lib/types";

export const metadata = { title: "Orders" };

type Params = { status?: string; search?: string; page?: string };

export default async function AdminOrdersPage({ searchParams }: { searchParams: Promise<Params> }) {
  const params = await searchParams;
  const status = (["CONFIRMED", "DELIVERED", "CANCELLED"] as const).find((s) => s === params.status);
  const { orders, counts } = await api<AdminOrders>("/admin/orders", { query: { status, search: params.search, page: Number(params.page) || 0 } });

  const tabs: { status?: OrderStatus; text: string; count: number }[] = [
    { text: "All", count: counts.all },
    { status: "CONFIRMED", text: "To deliver", count: counts.confirmed },
    { status: "DELIVERED", text: "Delivered", count: counts.delivered },
    { status: "CANCELLED", text: "Cancelled", count: counts.cancelled },
  ];

  return (
    <>
      <AdminHead title="Orders" note="Mark orders delivered when they arrive, or cancel them before they ship." />

      <div className="risk-tabs" role="group" aria-label="Filter by status">
        {tabs.map((t) => (
          <Link key={t.text} href={t.status ? `/admin/orders?status=${t.status}` : "/admin/orders"} className={status === t.status ? "active" : undefined}>
            <b>{number(t.count)}</b> {t.text}
          </Link>
        ))}
      </div>

      <form className="filter-row" action="/admin/orders">
        {status && <input type="hidden" name="status" value={status} />}
        <div className="field">
          <label htmlFor="search">Order or customer</label>
          <input id="search" type="search" name="search" placeholder="NH-..., name or email" defaultValue={params.search} />
        </div>
        <button className="btn secondary small" type="submit">
          Search
        </button>
        <Link className="small" href="/admin/orders">
          Clear
        </Link>
      </form>

      <section className="panel table-scroll">
        <table className="data">
          <thead>
            <tr>
              <th>Order</th>
              <th>Customer</th>
              <th>Placed</th>
              <th className="num">Items</th>
              <th className="num">Total</th>
              <th>Payment</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {orders.items.map((o) => (
              <tr key={o.orderNumber}>
                <td className="nowrap">
                  <Link href={`/admin/orders/${o.orderNumber}`}>{o.orderNumber}</Link>
                </td>
                <td>
                  <Link className="row-link" href={`/admin/customers/${o.customerId}`}>
                    <strong>{o.customerName}</strong>
                  </Link>
                  <div className="small muted">{o.customerEmail}</div>
                </td>
                <td>{dateTime(o.placedAt)}</td>
                <td className="num">{o.items}</td>
                <td className="num">{money(o.total)}</td>
                <td>
                  {label(o.paymentMethod)}
                  {o.paymentStatus && (
                    <>
                      {" "}
                      <span className={`status-pill ${o.paymentStatus}`}>{label(o.paymentStatus)}</span>
                    </>
                  )}
                </td>
                <td>
                  <span className={`status-pill ${o.status}`}>{label(o.status)}</span>
                </td>
              </tr>
            ))}
            {orders.items.length === 0 && (
              <tr>
                <td colSpan={7} className="muted">
                  No orders match.
                </td>
              </tr>
            )}
          </tbody>
        </table>
        <Pagination page={orders.page} totalPages={orders.totalPages} href={(p) => `/admin/orders${withPage(params, p)}`} />
      </section>
    </>
  );
}
