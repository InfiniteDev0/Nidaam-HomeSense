"use client";

import { useRef, useTransition } from "react";
import { usePathname, useRouter } from "next/navigation";
import type { Category } from "@/lib/types";

type Props = {
  categories: Category[];
  tags: string[];
  current: { q?: string; category?: string; type?: string; minPrice?: string; maxPrice?: string; tags: string[] };
};

/** Filter panel that updates the results in place and keeps the URL shareable. */
export function CatalogFilters({ categories, tags, current }: Props) {
  const router = useRouter();
  const pathname = usePathname();
  const form = useRef<HTMLFormElement>(null);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const [pending, startTransition] = useTransition();
  const active = categories.find((c) => c.id === current.category);

  function apply() {
    if (!form.current) return;
    const params = new URLSearchParams();
    new FormData(form.current).forEach((value, key) => {
      if (value !== "") params.append(key, String(value));
    });
    // Switching room clears a type that belongs to the old room.
    const room = params.get("category");
    if (params.get("type") && !categories.find((c) => c.id === room)?.types.some((t) => t.code === params.get("type"))) {
      params.delete("type");
    }
    startTransition(() => router.replace(`${pathname}${params.size ? `?${params}` : ""}`, { scroll: false }));
  }

  return (
    <form
      id="catalog-filter"
      ref={form}
      className="filters"
      action="/catalog"
      aria-label="Filter products"
      aria-busy={pending}
      onChange={(event) => {
        if (event.target instanceof HTMLInputElement && event.target.type === "number") {
          clearTimeout(timer.current);
          timer.current = setTimeout(apply, 400);
        } else {
          apply();
        }
      }}
      onSubmit={(event) => {
        event.preventDefault();
        apply();
      }}
    >
      {current.q && <input type="hidden" name="q" value={current.q} />}
      <fieldset>
        <legend>Room</legend>
        <label className="check">
          <input type="radio" name="category" value="" defaultChecked={!current.category} /> All rooms
        </label>
        {categories.map((c) => (
          <label className="check" key={c.id}>
            <input type="radio" name="category" value={c.id} defaultChecked={c.id === current.category} />
            <span>{c.name}</span>
          </label>
        ))}
      </fieldset>
      {active && (
        <fieldset>
          <legend>Type</legend>
          <label className="check">
            <input type="radio" name="type" value="" defaultChecked={!current.type} /> All types
          </label>
          {active.types.map((t) => (
            <label className="check" key={t.code}>
              <input type="radio" name="type" value={t.code} defaultChecked={t.code === current.type} />
              <span>{t.name}</span>
            </label>
          ))}
        </fieldset>
      )}
      <fieldset>
        <legend>Price</legend>
        <div className="price-range">
          <div>
            <label className="sr-only" htmlFor="minPrice">
              Minimum price
            </label>
            <input id="minPrice" type="number" min={0} step={10} name="minPrice" placeholder="Min $" defaultValue={current.minPrice} />
          </div>
          <div>
            <label className="sr-only" htmlFor="maxPrice">
              Maximum price
            </label>
            <input id="maxPrice" type="number" min={0} step={10} name="maxPrice" placeholder="Max $" defaultValue={current.maxPrice} />
          </div>
        </div>
      </fieldset>
      <fieldset>
        <legend>Tags</legend>
        <div className="tag-list">
          {tags.map((tag) => (
            <label key={tag}>
              <input type="checkbox" name="tags" value={tag} defaultChecked={current.tags.includes(tag)} />
              <span>{tag}</span>
            </label>
          ))}
        </div>
      </fieldset>
      <noscript>
        <button className="btn block" type="submit">
          Apply filters
        </button>
      </noscript>
      <a className="small" href="/catalog">
        Clear all filters
      </a>
    </form>
  );
}

/** The sort menu sits beside the results but belongs to the filter form. */
export function SortSelect({ value }: { value?: string }) {
  return (
    <div>
      <label className="sr-only" htmlFor="sort">
        Sort by
      </label>
      <select
        id="sort"
        name="sort"
        form="catalog-filter"
        defaultValue={value ?? ""}
        onChange={(event) => event.currentTarget.form?.requestSubmit()}
      >
        <option value="">Most popular</option>
        <option value="price_asc">Price: low to high</option>
        <option value="price_desc">Price: high to low</option>
        <option value="rating">Top rated</option>
        <option value="newest">Newest</option>
      </select>
    </div>
  );
}
