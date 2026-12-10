import Link from "next/link";
import { dateTime, label, money } from "@/lib/format";
import type { Order } from "@/lib/types";

/** Lines, totals, delivery and payment for one order. Used by the customer and the admin views. */
export function OrderDetail({ order, productLinks = true, children }: { order: Order; productLinks?: boolean; children?: React.ReactNode }) {
  const steps = [
    { text: `Placed ${dateTime(order.placedAt)}`, done: true },
    order.status === "CANCELLED"
      ? { text: `Cancelled ${dateTime(order.cancelledAt)}`, done: true }
      : { text: order.deliveredAt ? `Delivered ${dateTime(order.deliveredAt)}` : "Out for delivery within 7 days", done: !!order.deliveredAt },
  ];

  return (
    <div className="two-col">
      <div className="panel table-scroll">
        <table className="data">
          <thead>
            <tr>
              <th>Item</th>
              <th className="num">Qty</th>
              <th className="num">Price</th>
              <th className="num">Total</th>
            </tr>
          </thead>
          <tbody>
            {order.items.map((item) => (
              <tr key={item.productId}>
                <td>{productLinks ? <Link href={`/product/${item.productId}`}>{item.productName}</Link> : item.productName}</td>
                <td className="num">{item.quantity}</td>
                <td className="num">{money(item.unitPrice)}</td>
                <td className="num">{money(item.lineTotal)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <aside className="panel">
        <p>
          <span className={`status-pill ${order.status}`}>{label(order.status)}</span>
        </p>
        <ul className="timeline">
          {steps.map((step) => (
            <li key={step.text} className={step.done ? "done" : undefined}>
              {step.text}
            </li>
          ))}
        </ul>
        <br />
        <div className="summary-row">
          <span>Subtotal</span>
          <span>{money(order.subtotal)}</span>
        </div>
        {order.discountAmount > 0 && (
          <div className="summary-row">
            <span>Discount ({order.promoCode})</span>
            <span>-{money(order.discountAmount)}</span>
          </div>
        )}
        <div className="summary-row">
          <span>Delivery</span>
          <span>{order.shippingFee === 0 ? "Free" : money(order.shippingFee)}</span>
        </div>
        <div className="summary-row total">
          <span>Total</span>
          <span>{money(order.total)}</span>
        </div>
        <br />
        <p className="field-label">Delivering to</p>
        <p className="small">{order.shipFullName}</p>
        <p className="small">
          {order.shipAddress}, {order.shipCity}
        </p>
        <p className="small">{order.shipPhone}</p>
        {order.payment && (
          <>
            <br />
            <p className="field-label">Payment (simulated)</p>
            <p className="small">
              {order.payment.methodLabel} <span className={`status-pill ${order.payment.status}`}>{label(order.payment.status)}</span>
            </p>
            <p className="small muted">Reference {order.payment.reference}</p>
          </>
        )}
        {children}
      </aside>
    </div>
  );
}
