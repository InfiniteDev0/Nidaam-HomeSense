import Link from "next/link";
import { Pagination } from "@/components/Pagination";
import { api } from "@/lib/api";
import { date, label, money } from "@/lib/format";
import { requireCustomer } from "@/lib/session";
import type { OrderSummary, Page } from "@/lib/types";

export const metadata = { title: "Your orders" };

export default async function OrdersPage({ searchParams }: { searchParams: Promise<{ page?: string }> }) {
  await requireCustomer("/orders");
  const page = Math.max(0, Number((await searchParams).page) || 0);
  const orders = await api<Page<OrderSummary>>("/orders", { query: { page } });

  return (
    <div className="wrap page">
      <h1>Your orders</h1>
      {orders.items.length === 0 ? (
        <div className="empty">
          <h2>No orders yet</h2>
          <p>When you place an order, it will appear here.</p>
          <Link className="btn" href="/catalog">
            Browse furniture
          </Link>
        </div>
      ) : (
        <div className="panel table-scroll">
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
              {orders.items.map((o) => (
                <tr key={o.orderNumber}>
                  <td>
                    <Link href={`/orders/${o.orderNumber}`}>{o.orderNumber}</Link>
                  </td>
                  <td>{date(o.placedAt)}</td>
                  <td>
                    <span className={`status-pill ${o.status}`}>{label(o.status)}</span>
                  </td>
                  <td className="num">{money(o.total)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pagination page={orders.page} totalPages={orders.totalPages} newer href={(p) => (p > 0 ? `/orders?page=${p}` : "/orders")} />
    </div>
  );
}
