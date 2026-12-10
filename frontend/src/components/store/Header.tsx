import Link from "next/link";
import { optional } from "@/lib/api";
import { signOut } from "@/lib/actions/auth";
import { currentUser } from "@/lib/session";
import type { Category, Counts } from "@/lib/types";

export async function Header({ query }: { query?: string }) {
  const [user, categories] = await Promise.all([currentUser(), optional<Category[]>("/catalog/categories", { anonymous: true })]);
  const counts = user?.role === "CUSTOMER" ? await optional<Counts>("/account/counts") : null;

  return (
    <header className="site-header">
      <div className="wrap header-row">
        <Link className="brand" href="/" aria-label="Nidaam HomeSense home">
          <b>Nidaam</b>
          <span>HomeSense</span>
        </Link>
        <form className="search" role="search" action="/catalog">
          <label className="sr-only" htmlFor="site-search">
            Search furniture
          </label>
          <input id="site-search" type="search" name="q" placeholder="Search sofas, oak, small spaces" defaultValue={query} />
          <button type="submit">Search</button>
        </form>
        <nav className="actions" aria-label="Account">
          {!user && (
            <>
              <Link href="/login">Sign in</Link>
              <Link href="/register">Join</Link>
            </>
          )}
          {user?.role === "ADMIN" && <Link href="/admin">Admin portal</Link>}
          {user?.role === "CUSTOMER" && (
            <>
              <Link href="/profile" aria-label="Your account and offers">
                <span className="label">Hi, {user.firstName}</span>
                {counts && counts.unreadOffers > 0 && (
                  <span className="badge-count" title="New offers">
                    {counts.unreadOffers}
                  </span>
                )}
              </Link>
              <Link href="/wishlist">
                <span className="label">Saved</span>
                <span className="sr-only">Your wishlist</span>
                {counts && counts.wishlistItems > 0 && <span className="badge-count">{counts.wishlistItems}</span>}
              </Link>
              <Link href="/orders">
                <span className="label">Orders</span>
                <span className="sr-only">Your orders</span>
              </Link>
              <Link href="/cart">
                Cart <span className="badge-count">{counts?.cartItems ?? 0}</span>
              </Link>
            </>
          )}
          {user && (
            <form action={signOut}>
              <button className="link" type="submit">
                Sign out
              </button>
            </form>
          )}
        </nav>
      </div>
      <nav className="main-nav" aria-label="Rooms">
        <ul className="wrap">
          <li>
            <Link href="/catalog">All furniture</Link>
          </li>
          {categories?.map((c) => (
            <li key={c.id}>
              <Link href={`/catalog?category=${c.id}`}>{c.name}</Link>
            </li>
          ))}
        </ul>
      </nav>
    </header>
  );
}
