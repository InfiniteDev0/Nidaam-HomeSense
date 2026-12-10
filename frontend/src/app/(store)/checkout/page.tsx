import Link from "next/link";
import { redirect } from "next/navigation";
import { CheckoutForm } from "@/components/store/CheckoutForm";
import { api } from "@/lib/api";
import { money } from "@/lib/format";
import { requireCustomer } from "@/lib/session";
import type { Account, CheckoutSummary } from "@/lib/types";

export const metadata = { title: "Checkout" };

export default async function CheckoutPage({ searchParams }: { searchParams: Promise<{ offer?: string }> }) {
  const user = await requireCustomer("/checkout");
  const { offer } = await searchParams;
  const [summary, account] = await Promise.all([api<CheckoutSummary>("/checkout", { query: { offer } }), api<Account>("/account")]);
  if (summary.cart.lines.length === 0) redirect("/cart");
  if (!summary.cart.allAvailable) redirect("/cart");

  const applied = summary.appliedOffer;
  return (
    <div className="wrap page">
      <h1>Checkout</h1>
      <div className="two-col">
        <CheckoutForm
          defaults={{ shipFullName: user.fullName, shipPhone: account.phone ?? "", shipAddress: account.addressLine ?? "", shipCity: account.city ?? "" }}
          offerCode={applied?.code ?? null}
          totalLabel={money(summary.total)}
        />

        <aside className="panel">
          <h2>Your order</h2>
          <br />
          {summary.cart.lines.map((line) => (
            <div className="summary-row small" key={line.product.id}>
              <span>
                {line.quantity} × {line.product.name}
              </span>
              <span>{money(line.lineTotal)}</span>
            </div>
          ))}
          <hr />
          {summary.offers.length > 0 && (
            <div>
              <p className="field-label">Your private offers</p>
              <div className="offer-options">
                {summary.offers.map((o) => {
                  const isApplied = applied?.code === o.code;
                  return (
                    <Link key={o.code} className={`offer-option${isApplied ? " applied" : ""}`} href={isApplied ? "/checkout" : `/checkout?offer=${o.code}`}>
                      <span>{o.discountPercent}% off</span>
                      <span className="small">{isApplied ? "Applied. Remove" : "Apply"}</span>
                    </Link>
                  );
                })}
              </div>
            </div>
          )}
          <div className="summary-row">
            <span>Subtotal</span>
            <span>{money(summary.subtotal)}</span>
          </div>
          {applied && (
            <div className="summary-row">
              <span>Offer, {applied.discountPercent}% off</span>
              <span>-{money(summary.discount)}</span>
            </div>
          )}
          <div className="summary-row">
            <span>Delivery</span>
            <span>{summary.shipping === 0 ? "Free" : money(summary.shipping)}</span>
          </div>
          <div className="summary-row total">
            <span>Total</span>
            <span>{money(summary.total)}</span>
          </div>
        </aside>
      </div>
    </div>
  );
}
