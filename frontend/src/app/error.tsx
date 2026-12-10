"use client";

import Link from "next/link";

export default function ErrorPage({ reset }: { error: Error; reset: () => void }) {
  return (
    <main className="wrap error-page">
      <h1>Something went wrong on our side</h1>
      <p>Please try again in a moment. Nothing in your cart has been lost.</p>
      <div className="hero-actions" style={{ justifyContent: "center" }}>
        <button className="btn" type="button" onClick={reset}>
          Try again
        </button>
        <Link className="btn secondary" href="/">
          Back to the store
        </Link>
      </div>
    </main>
  );
}
