import Link from "next/link";

export function Footer() {
  return (
    <footer className="site-footer">
      <div className="wrap">
        <div>
          <strong>Nidaam HomeSense</strong>
          <br />
          Considered furniture for every room.
        </div>
        <div>
          Free delivery on orders of $500 or more.
          <br />
          Prices in US dollars.
        </div>
        <div>
          <Link href="/catalog">Browse the collection</Link>
        </div>
      </div>
    </footer>
  );
}
