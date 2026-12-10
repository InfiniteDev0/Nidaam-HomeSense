import type { Metadata } from "next";
import Link from "next/link";
import { CatalogFilters, SortSelect } from "@/components/store/CatalogFilters";
import { ProductCard } from "@/components/store/ProductCard";
import { Pagination, withPage } from "@/components/Pagination";
import { api, optional } from "@/lib/api";
import { plural } from "@/lib/format";
import type { Category, Page, Product } from "@/lib/types";

type Params = Record<string, string | string[] | undefined>;

const one = (value: string | string[] | undefined) => (Array.isArray(value) ? value[0] : value) || undefined;
const many = (value: string | string[] | undefined) => (value === undefined ? [] : Array.isArray(value) ? value : [value]);

export async function generateMetadata({ searchParams }: { searchParams: Promise<Params> }): Promise<Metadata> {
  const params = await searchParams;
  return { title: one(params.q) ? `Search: ${one(params.q)}` : "All furniture" };
}

export default async function CatalogPage({ searchParams }: { searchParams: Promise<Params> }) {
  const params = await searchParams;
  const filter = {
    q: one(params.q),
    category: one(params.category),
    type: one(params.type),
    minPrice: one(params.minPrice),
    maxPrice: one(params.maxPrice),
    tags: many(params.tags),
    sort: one(params.sort),
  };
  const page = Math.max(0, Number(one(params.page)) || 0);

  const [results, categories, tags] = await Promise.all([
    api<Page<Product>>("/catalog/products", { query: { ...filter, page } }),
    optional<Category[]>("/catalog/categories", { anonymous: true }),
    optional<string[]>("/catalog/tags", { anonymous: true }),
  ]);
  const room = categories?.find((c) => c.id === filter.category);
  const heading = filter.q ? `Results for “${filter.q}”` : (room?.name ?? "All furniture");

  return (
    <div className="wrap catalog">
      <aside>
        {/* Resets when the header search or room links change what is being browsed. */}
        <CatalogFilters key={`${filter.q}|${filter.category}`} categories={categories ?? []} tags={tags ?? []} current={filter} />
      </aside>

      <section id="results" aria-live="polite">
        <div className="results-head">
          <div>
            <h1>{heading}</h1>
            <p className="muted">{plural(results.totalItems, "item")}</p>
          </div>
          <SortSelect value={filter.sort} />
        </div>
        {results.items.length > 0 ? (
          <div className="grid">
            {results.items.map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </div>
        ) : (
          <div className="empty">
            <h2>Nothing matches those filters</h2>
            <p>Try a wider price range or fewer tags.</p>
            <Link className="btn secondary" href="/catalog">
              Clear all filters
            </Link>
          </div>
        )}
        <Pagination page={results.page} totalPages={results.totalPages} href={(p) => `/catalog${withPage(params, p)}`} />
      </section>
    </div>
  );
}
