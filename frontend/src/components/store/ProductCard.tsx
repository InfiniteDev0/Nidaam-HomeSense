import Link from "next/link";
import { ClickableCard } from "./ClickableCard";
import { productArt } from "@/lib/art";
import { money } from "@/lib/format";
import type { Product } from "@/lib/types";

export function Stars({ value, label }: { value: number; label?: string }) {
  // value is the nearest half star as 0 to 50, matching the .s0 to .s50 widths in the stylesheet.
  const className = `stars s${Math.max(0, Math.min(50, value))}`;
  return label ? <span className={className} role="img" aria-label={label} /> : <span className={className} aria-hidden="true" />;
}

export function ProductCard({ product, because }: { product: Product; because?: string | null }) {
  return (
    <ClickableCard className="card" href={`/product/${product.id}`}>
      <Link className="card-media" href={`/product/${product.id}`} draggable={false}>
        <img src={productArt(product)} alt={product.name} width={400} height={300} loading="lazy" draggable={false} />
      </Link>
      <div className="card-body">
        {because && <span className="because">Because you liked {because}</span>}
        <span className="card-title">{product.name}</span>
        <span className="card-meta">{product.material}</span>
        <div className="card-foot">
          <span className="price">{money(product.price)}</span>
          {product.ratingCount > 0 && (
            <span className="rating">
              <Stars value={product.starClass} label={`${product.ratingAvg} out of 5 stars`} />
              <span>{product.ratingCount}</span>
            </span>
          )}
          {product.stock <= 0 && <span className="stock OUT">Sold out</span>}
        </div>
      </div>
    </ClickableCard>
  );
}
