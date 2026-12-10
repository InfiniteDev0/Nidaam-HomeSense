import { optional } from "@/lib/api";
import type { Feed, Product } from "@/lib/types";
import { ProductCard } from "./ProductCard";
import { Shelf } from "./Shelf";

/**
 * These load inside Suspense boundaries, so the page shows straight away and a slow
 * model only delays its own shelf. If the API cannot answer, the shelf is left out.
 */
export async function RecommendedShelf({ exclude }: { exclude?: string }) {
  const feed = await optional<Feed>("/recommendations", { query: { exclude } });
  if (!feed || feed.items.length === 0) return null;
  return (
    <Shelf
      id="feed-title"
      title={feed.title}
      intro={feed.personalised ? "Chosen from what you have browsed and bought." : "The pieces other shoppers keep coming back to."}
    >
      {feed.items.map((item) => (
        <ProductCard key={item.product.id} product={item.product} because={item.becauseOf} />
      ))}
    </Shelf>
  );
}

export async function SimilarShelf({ productId }: { productId: string }) {
  const items = await optional<Product[]>(`/catalog/products/${encodeURIComponent(productId)}/similar`);
  if (!items || items.length === 0) return null;
  return (
    <Shelf id="similar-title" title="Similar items" intro="Alternatives based on this piece and what you have been looking at.">
      {items.map((product) => (
        <ProductCard key={product.id} product={product} />
      ))}
    </Shelf>
  );
}
