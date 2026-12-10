import Link from "next/link";
import { AdminHead, TableView } from "@/components/admin/Bits";
import { BarList, RiskBar, SalesLine } from "@/components/admin/Charts";
import { api } from "@/lib/api";
import { dateTime, money, moneyShort, number, percent } from "@/lib/format";
import type { DashboardStats } from "@/lib/types";

export const metadata = { title: "Dashboard" };

export default async function DashboardPage() {
  const stats = await api<DashboardStats>("/admin/dashboard");

  return (
    <>
      <AdminHead title="Dashboard" note={stats.lastScoredAt && `Churn scores last updated ${dateTime(stats.lastScoredAt)}`} />

      <div className="tiles">
        <div className="tile">
          <div className="tile-label">Total sales</div>
          <div className="tile-value">{moneyShort(stats.totalSales)}</div>
          <div className="tile-note">
            {number(stats.totalOrders)} orders, {money(stats.averageOrderValue)} average
          </div>
        </div>
        <div className="tile">
          <div className="tile-label">Active users, last 30 days</div>
          <div className="tile-value">{number(stats.activeUsers)}</div>
          <div className="tile-note">
            {percent(stats.activeRate)} of {number(stats.totalCustomers)} customers
          </div>
        </div>
        <div className="tile">
          <div className="tile-label">Overall churn rate</div>
          <div className="tile-value">{percent(stats.churnRate)}</div>
          <div className="tile-note">
            {number(stats.churnedCustomers)} of {number(stats.eligibleCustomers)} customers inactive for 90+ days
          </div>
        </div>
        <div className="tile">
          <div className="tile-label">Customers at risk</div>
          <div className="tile-value">{number(stats.atRiskCustomers)}</div>
          <div className="tile-note">
            Seen in the last 90 days. <Link href="/admin/churn?risk=HIGH&activeOnly=true">Review high risk</Link>
          </div>
        </div>
      </div>

      <div className="chart-grid">
        <section className="chart-card wide">
          <h2>Monthly sales</h2>
          <p className="muted small">Order revenue over the last 12 months, excluding cancelled orders</p>
          <SalesLine points={stats.monthlySales} />
          <TableView head={[{ text: "Month" }, { text: "Sales", num: true }]} rows={stats.monthlySales.map((m) => [m.label, money(m.value)])} />
        </section>

        <section className="chart-card">
          <h2>Top-selling categories</h2>
          <p className="muted small">Lifetime revenue by room</p>
          <BarList items={stats.topCategories} format="money" />
          <TableView head={[{ text: "Category" }, { text: "Revenue", num: true }]} rows={stats.topCategories.map((c) => [c.label, money(c.value)])} />
        </section>

        <section className="chart-card">
          <h2>Predicted churn risk</h2>
          <p className="muted small">Share of customers in each risk band</p>
          {stats.riskSegments.length > 0 ? (
            <>
              <RiskBar segments={stats.riskSegments} />
              <TableView
                head={[{ text: "Band" }, { text: "Customers", num: true }, { text: "Share", num: true }]}
                rows={stats.riskSegments.map((s) => [s.label, number(s.count), `${s.percent}%`])}
              />
            </>
          ) : (
            <p className="muted">No scoring run has finished yet.</p>
          )}
        </section>
      </div>
    </>
  );
}
