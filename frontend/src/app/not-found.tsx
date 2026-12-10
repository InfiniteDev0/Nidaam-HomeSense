import Link from "next/link";

export const metadata = { title: "Page not found" };

export default function NotFound() {
  return (
    <main className="wrap error-page">
      <h1>We could not find that page</h1>
      <p>It may have moved, or the item may no longer be in the collection.</p>
      <Link className="btn" href="/catalog">
        Browse furniture
      </Link>
    </main>
  );
}
