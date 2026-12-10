import Link from "next/link";
import { ProductCard } from "@/components/store/ProductCard";
import { SaveButton } from "@/components/store/SaveButton";
import { api } from "@/lib/api";
import { plural } from "@/lib/format";
import { requireCustomer } from "@/lib/session";
import type { Product } from "@/lib/types";

export const metadata = { title: "Saved for later" };

export default async function WishlistPage() {
  await requireCustomer("/wishlist");
  const products = await api<Product[]>("/wishlist");

  return (
    <div className="wrap page">
      <h1>Saved for later</h1>
      {products.length === 0 ? (
        <div className="empty">
          <h2>Nothing saved yet</h2>
          <p>Press Save on any piece to keep it here while you decide.</p>
          <Link className="btn" href="/catalog">
            Browse furniture
          </Link>
        </div>
      ) : (
        <>
          <p className="muted" style={{ marginBottom: 14 }}>
            {plural(products.length, "piece")}
          </p>
          <div className="grid">
            {products.map((product) => (
              <div className="card-wrap" key={product.id}>
                <ProductCard product={product} />
                <SaveButton productId={product.id} saved back="/wishlist" compact />
              </div>
            ))}
          </div>
        </>
      )}
    </div>
  );
}
