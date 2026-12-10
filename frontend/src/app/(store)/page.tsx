import { Suspense } from "react";
import Link from "next/link";
import { ProductCard } from "@/components/store/ProductCard";
import { ShelfPlaceholder } from "@/components/store/Shelf";
import { RecommendedShelf } from "@/components/store/Shelves";
import { api, optional } from "@/lib/api";
import { artUrl, photoUrl } from "@/lib/art";
import { date } from "@/lib/format";
import type { Category, Home } from "@/lib/types";

export const metadata = { title: "Furniture for every room" };

// One product photo per room (from photos/); a room without one shows a drawing instead.
const ROOM_PHOTOS: Record<string, string> = {
  "living-room": "NH-SOF-0001.jpg",
  bedroom: "NH-BED-0001.jpg",
  dining: "NH-DIT-0001.jpg",
  office: "NH-OFC-0001-2.jpg",
  outdoor: "NH-PAT-0001.jpg",
  decor: "NH-LAM-0001.jpg",
};

const ROOM_COLOURS = [
  ["B2603E", "6E4A32"],
  ["C8A06E", "8F6B42"],
  ["6F4A2F", "C9A877"],
  ["39454C", "B79B6B"],
  ["4F6146", "A98B5D"],
  ["B5573A", "E8D7BC"],
];

export default async function HomePage() {
  const [home, categories] = await Promise.all([api<Home>("/home"), optional<Category[]>("/catalog/categories", { anonymous: true })]);
  const offer = home.offer;

  return (
    <div className="wrap">
      {offer && (
        <aside className="offer-banner" aria-label="Your private offer">
          <div>
            <strong>{offer.discountPercent}% off, just for you</strong>
            <div className="small">{offer.message}</div>
          </div>
          <div className="small">
            Use code <code>{offer.code}</code> by {date(offer.expiresAt)}
          </div>
          <Link href="/catalog">Start browsing</Link>
        </aside>
      )}

      <section className="hero">
        <div>
          <span className="eyebrow">Order at home</span>
          <h1>Furniture that brings a room together.</h1>
          <p>
            Solid frames, honest materials and pieces chosen to work with what you already own. Delivered to your door, free on orders of
            $500 or more.
          </p>
          <div className="hero-actions">
            <Link className="btn" href="/catalog">
              Shop the collection
            </Link>
            <Link className="btn secondary" href="/catalog?category=living-room">
              Living room
            </Link>
          </div>
        </div>
        <img src="/images/hero-room.jpg" alt="A calm living room with a cream corner sofa, an oak coffee table and a striped rug" width={736} height={572} fetchPriority="high" />
      </section>

      <Suspense fallback={<ShelfPlaceholder />}>
        <RecommendedShelf />
      </Suspense>

      {categories && categories.length > 0 && (
        <section className="section" aria-labelledby="rooms-title">
          <div className="section-head">
            <h2 id="rooms-title">Shop by room</h2>
          </div>
          <div className="room-grid">
            {categories.map((category, index) => {
              const [main, accent] = ROOM_COLOURS[index % ROOM_COLOURS.length];
              return (
                <Link className="room" key={category.id} href={`/catalog?category=${category.id}`}>
                  <img
                    src={ROOM_PHOTOS[category.id] ? photoUrl(ROOM_PHOTOS[category.id]) : artUrl(category.types[0]?.code ?? "generic", main, accent)}
                    alt=""
                    width={400}
                    height={300}
                    loading="lazy"
                  />
                  <h3>{category.name}</h3>
                </Link>
              );
            })}
          </div>
        </section>
      )}

      <section className="section" aria-labelledby="best-title">
        <div className="section-head">
          <div>
            <h2 id="best-title">Best sellers</h2>
            <p>The pieces our customers order most.</p>
          </div>
          <Link href="/catalog">See all</Link>
        </div>
        <div className="grid">
          {home.bestSellers.map((product) => (
            <ProductCard key={product.id} product={product} />
          ))}
        </div>
      </section>
    </div>
  );
}
