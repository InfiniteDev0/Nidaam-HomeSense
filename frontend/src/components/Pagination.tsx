import Link from "next/link";

type Props = {
  page: number;
  totalPages: number;
  /** Builds the link for a zero-based page number. */
  href: (page: number) => string;
  newer?: boolean;
  label?: string;
};

export function Pagination({ page, totalPages, href, newer = false, label = "Pages" }: Props) {
  if (totalPages <= 1) return null;
  const previous = newer ? "← Newer" : "← Previous";
  const next = newer ? "Older →" : "Next →";
  return (
    <nav className="pagination" aria-label={label}>
      {page > 0 ? <Link href={href(page - 1)}>{previous}</Link> : <span className="disabled">{previous}</span>}
      <span>
        Page {page + 1} of {totalPages}
      </span>
      {page < totalPages - 1 ? <Link href={href(page + 1)}>{next}</Link> : <span className="disabled">{next}</span>}
    </nav>
  );
}

/** Copies the current filters into a query string, replacing one page parameter. */
export function withPage(params: Record<string, string | string[] | undefined>, page: number, key = "page") {
  const query = new URLSearchParams();
  for (const [name, value] of Object.entries(params)) {
    if (name === key || value === undefined || value === "") continue;
    (Array.isArray(value) ? value : [value]).forEach((v) => query.append(name, v));
  }
  if (page > 0) query.set(key, String(page));
  const text = query.toString();
  return text ? `?${text}` : "";
}
