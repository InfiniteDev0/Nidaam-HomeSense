"use client";

import { useEffect, useState } from "react";
import { addToCart, stockLevel } from "@/lib/actions/store";
import { SubmitButton } from "@/components/SubmitButton";
import type { StockStatus } from "@/lib/types";

type Stock = { stock: number; status: StockStatus; label: string };

/** Quantity, add-to-cart and a stock line that keeps itself current while the tab is open. */
export function BuyBox({ productId, initial, signedIn }: { productId: string; initial: Stock; signedIn: boolean }) {
  const [stock, setStock] = useState(initial);

  useEffect(() => {
    async function refresh() {
      if (document.hidden) return;
      const latest = await stockLevel(productId);
      if (latest) setStock(latest);
    }
    const timer = setInterval(refresh, 8000);
    document.addEventListener("visibilitychange", refresh);
    return () => {
      clearInterval(timer);
      document.removeEventListener("visibilitychange", refresh);
    };
  }, [productId]);

  const soldOut = stock.stock <= 0;
  return (
    <>
      <span className={`stock ${stock.status}`} aria-live="polite">
        {stock.label}
      </span>
      <form action={addToCart} className="buy-form">
        <input type="hidden" name="productId" value={productId} />
        <div className="buy-row">
          <div className="field">
            <label htmlFor="quantity">Quantity</label>
            <input id="quantity" name="quantity" type="number" defaultValue={1} min={1} max={Math.min(10, Math.max(1, stock.stock))} />
          </div>
          <SubmitButton disabled={soldOut} busyText="Adding…">
            {soldOut ? "Out of stock" : "Add to cart"}
          </SubmitButton>
        </div>
        {!signedIn && <p className="small muted">You will be asked to sign in first.</p>}
      </form>
    </>
  );
}
