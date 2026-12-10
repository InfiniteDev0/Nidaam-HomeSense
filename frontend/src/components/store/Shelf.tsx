"use client";

import { useRef } from "react";

/** A horizontal row of cards with previous and next buttons. */
export function Shelf({ id, title, intro, children }: { id: string; title: string; intro: string; children: React.ReactNode }) {
  const track = useRef<HTMLDivElement>(null);
  const scroll = (direction: number) => track.current?.scrollBy({ left: direction * track.current.clientWidth * 0.85, behavior: "smooth" });

  return (
    <section className="section" aria-labelledby={id}>
      <div className="section-head">
        <div>
          <h2 id={id}>{title}</h2>
          <p>{intro}</p>
        </div>
        <div className="carousel-controls">
          <button type="button" onClick={() => scroll(-1)} aria-label="Previous products">
            ←
          </button>
          <button type="button" onClick={() => scroll(1)} aria-label="More products">
            →
          </button>
        </div>
      </div>
      <div className="carousel">
        <div className="carousel-track" ref={track}>
          {children}
        </div>
      </div>
    </section>
  );
}

export function ShelfPlaceholder() {
  return (
    <div className="shelf-slot">
      <div className="shelf-placeholder" aria-hidden="true">
        <div />
        <div />
        <div />
        <div />
      </div>
    </div>
  );
}
