import Link from "next/link";
import { AdminHead } from "@/components/admin/Bits";
import { Pagination, withPage } from "@/components/Pagination";
import { setStock } from "@/lib/actions/admin";
import { api, optional } from "@/lib/api";
import { productArt } from "@/lib/art";
import { money, number } from "@/lib/format";
import type { Category, Page, Product } from "@/lib/types";

export const metadata = { title: "Inventory" };

type Params = { search?: string; category?: string; lowStock?: string; page?: string };

export default async function InventoryPage({ searchParams }: { searchParams: Promise<Params> }) {
  const params = await searchParams;
  const lowStock = params.lowStock === "true";
  const page = Number(params.page) || 0;
  const [products, categories] = await Promise.all([
    api<Page<Product>>("/admin/products", { query: { search: params.search, category: params.category, lowStock, page } }),
    optional<Category[]>("/catalog/categories", { anonymous: true }),
  ]);
  const returnQuery = withPage(params, products.page).replace(/^\?/, "");

  return (
    <>
      <AdminHead title="Inventory" note={`${number(products.totalItems)} products`}>
        <Link className="btn" href="/admin/products/new">
          Add product
        </Link>
      </AdminHead>

      <form className="filter-row" action="/admin/products">
        <div className="field">
          <label htmlFor="search">Product</label>
          <input id="search" type="search" name="search" placeholder="Name or SKU" defaultValue={params.search} />
        </div>
        <div className="field">
          <label htmlFor="category">Category</label>
          <select id="category" name="category" defaultValue={params.category ?? ""}>
            <option value="">All categories</option>
            {categories?.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>
        </div>
        <label className="check">
          <input type="checkbox" name="lowStock" value="true" defaultChecked={lowStock} /> Low stock only
        </label>
        <button className="btn secondary small" type="submit">
          Apply
        </button>
        <Link className="small" href="/admin/products">
          Clear
        </Link>
      </form>

      <section className="panel table-scroll">
        <table className="data">
          <thead>
            <tr>
              <th />
              <th>Product</th>
              <th>Category</th>
              <th className="num">Price</th>
              <th className="num">Sold</th>
              <th>Stock</th>
              <th>Status</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {products.items.map((p) => (
              <tr key={p.id}>
                <td>
                  <img className="thumb" src={productArt(p)} alt="" width={64} height={48} loading="lazy" />
                </td>
                <td>
                  <strong>{p.name}</strong>
                  <div className="small muted">{p.id}</div>
                </td>
                <td>
                  {p.categoryName} / {p.typeName}
                </td>
                <td className="num">{money(p.price)}</td>
                <td className="num">{number(p.soldCount)}</td>
                <td>
                  <form className="stock-form" action={setStock}>
                    <input type="hidden" name="id" value={p.id} />
                    <input type="hidden" name="returnQuery" value={returnQuery} />
                    <label className="sr-only" htmlFor={`stock-${p.id}`}>
                      Stock for {p.name}
                    </label>
                    <input id={`stock-${p.id}`} type="number" min={0} name="stock" defaultValue={p.stock} />
                    <button className="btn secondary small" type="submit">
                      Set
                    </button>
                  </form>
                  <span className={`stock small ${p.stockStatus}`}>{p.stockLabel}</span>
                </td>
                <td>{p.active ? "Visible" : "Hidden"}</td>
                <td>
                  <Link href={`/admin/products/${p.id}/edit`}>Edit</Link>
                </td>
              </tr>
            ))}
            {products.items.length === 0 && (
              <tr>
                <td colSpan={8} className="muted">
                  No products match these filters.
                </td>
              </tr>
            )}
          </tbody>
        </table>
        <Pagination page={products.page} totalPages={products.totalPages} href={(p) => `/admin/products${withPage(params, p)}`} />
      </section>
    </>
  );
}
