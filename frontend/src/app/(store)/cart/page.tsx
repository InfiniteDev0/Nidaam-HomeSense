import Link from "next/link";
import { AutoSubmitSelect } from "@/components/SubmitButton";
import { api } from "@/lib/api";
import { removeFromCart, updateCart } from "@/lib/actions/store";
import { productArt } from "@/lib/art";
import { money, plural } from "@/lib/format";
import { requireCustomer } from "@/lib/session";
import type { Cart } from "@/lib/types";

export const metadata = { title: "Your cart" };

export default async function CartPage() {
  await requireCustomer("/cart");
  const cart = await api<Cart>("/cart");

  return (
    <div className="wrap page">
      <h1>Your cart</h1>
      {cart.lines.length === 0 ? (
        <div className="empty">
          <h2>Your cart is empty</h2>
          <p>Find something for the room you have been meaning to finish.</p>
          <Link className="btn" href="/catalog">
            Browse furniture
          </Link>
        </div>
      ) : (
        <div className="two-col">
          <div className="panel">
            {cart.lines.map((line) => (
              <div className="cart-line" key={line.product.id}>
                <Link href={`/product/${line.product.id}`}>
                  <img src={productArt(line.product)} alt="" width={112} height={84} />
                </Link>
                <div>
                  <Link className="name" href={`/product/${line.product.id}`}>
                    {line.product.name}
                  </Link>
                  <div className="small muted">{money(line.product.price)} each</div>
                  {!line.available && (
                    <div className="stock OUT small">
                      {line.product.stock > 0 ? `Only ${line.product.stock} left. Lower the quantity.` : "Out of stock. Remove to continue."}
                    </div>
                  )}
                  <div className="controls">
                    <form action={updateCart}>
                      <input type="hidden" name="productId" value={line.product.id} />
                      <label className="sr-only" htmlFor={`qty-${line.product.id}`}>
                        Quantity
                      </label>
                      <AutoSubmitSelect id={`qty-${line.product.id}`} name="quantity" defaultValue={line.quantity}>
                        {Array.from({ length: Math.max(line.maxQuantity, line.quantity) }, (_, i) => i + 1).map((n) => (
                          <option key={n} value={n}>
                            {n}
                          </option>
                        ))}
                      </AutoSubmitSelect>
                      <noscript>
                        <button className="link-btn" type="submit">
                          Update
                        </button>
                      </noscript>
                    </form>
                    <form action={removeFromCart}>
                      <input type="hidden" name="productId" value={line.product.id} />
                      <button className="link-btn small" type="submit">
                        Remove
                      </button>
                    </form>
                  </div>
                </div>
                <div className="price">{money(line.lineTotal)}</div>
              </div>
            ))}
          </div>
          <aside className="panel">
            <h2>Summary</h2>
            <div className="summary-row">
              <span>{plural(cart.itemCount, "item")}</span>
              <span>{money(cart.subtotal)}</span>
            </div>
            <p className="small muted">Delivery and any offers are worked out at checkout.</p>
            {cart.allAvailable ? (
              <Link className="btn block" href="/checkout">
                Continue to checkout
              </Link>
            ) : (
              <p className="notice">Fix the items marked above to continue.</p>
            )}
          </aside>
        </div>
      )}
    </div>
  );
}
