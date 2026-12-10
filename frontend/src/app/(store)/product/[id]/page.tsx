import { Fragment, Suspense, cache } from "react";
import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Pagination } from "@/components/Pagination";
import { SubmitButton } from "@/components/SubmitButton";
import { BuyBox } from "@/components/store/BuyBox";
import { Stars } from "@/components/store/ProductCard";
import { SaveButton } from "@/components/store/SaveButton";
import { ShelfPlaceholder } from "@/components/store/Shelf";
import { RecommendedShelf, SimilarShelf } from "@/components/store/Shelves";
import { ApiError, api } from "@/lib/api";
import { postReview } from "@/lib/actions/store";
import { photoUrl, productArt } from "@/lib/art";
import { date, money } from "@/lib/format";
import { currentUser } from "@/lib/session";
import type { Page, ProductPage, Review } from "@/lib/types";

type Props = { params: Promise<{ id: string }>; searchParams: Promise<{ reviewPage?: string }> };

// Shared by the page and its metadata, so the product (and its view event) is fetched once per request.
const load = cache(async (id: string) => {
  try {
    return await api<ProductPage>(`/catalog/products/${encodeURIComponent(id)}`);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) notFound();
    throw error;
  }
});

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const { id } = await params;
  return { title: (await load(id)).product.name };
}

export default async function ProductRoute({ params, searchParams }: Props) {
  const { id } = await params;
  const reviewPage = Math.max(0, Number((await searchParams).reviewPage) || 0);
  const [page, user, reviews] = await Promise.all([
    load(id),
    currentUser(),
    api<Page<Review>>(`/catalog/products/${encodeURIComponent(id)}/reviews`, { query: { page: reviewPage }, anonymous: true }),
  ]);
  const { product, ratingBars, reviewEligibility, saved } = page;
  const isAdmin = user?.role === "ADMIN";

  return (
    <div className="wrap">
      <nav className="crumbs" aria-label="Breadcrumb">
        <Link href="/catalog">All furniture</Link> / <Link href={`/catalog?category=${product.category}`}>{product.categoryName}</Link> /{" "}
        <Link href={`/catalog?category=${product.category}&type=${product.type}`}>{product.typeName}</Link>
      </nav>

      <section className="product">
        <div className="product-art">
          <img src={productArt(product)} alt={product.name} width={400} height={300} />
          {product.photos?.length > 1 && (
            <div className="product-photos">
              {product.photos.slice(1).map((name, index) => (
                <a key={name} href={photoUrl(name)} target="_blank" rel="noopener">
                  <img src={photoUrl(name)} alt={`${product.name}, photo ${index + 2}`} width={160} height={120} loading="lazy" />
                </a>
              ))}
            </div>
          )}
        </div>
        <div className="product-info">
          <span className="eyebrow">{product.style} collection</span>
          <h1>{product.name}</h1>
          {product.ratingCount > 0 && (
            <a className="rating" href="#reviews">
              <Stars value={product.starClass} label={`${product.ratingAvg} out of 5 stars`} />
              <span>
                {product.ratingAvg} ({product.ratingCount} reviews)
              </span>
            </a>
          )}
          <div className="product-price">{money(product.price)}</div>
          {isAdmin ? (
            <>
              <span className={`stock ${product.stockStatus}`}>{product.stockLabel}</span>
              <p className="description">{product.description}</p>
              <Link className="btn secondary" href={`/admin/products/${product.id}/edit`}>
                Edit in admin portal
              </Link>
            </>
          ) : (
            <>
              <BuyBox productId={product.id} signedIn={!!user} initial={{ stock: product.stock, status: product.stockStatus, label: product.stockLabel }} />
              <p className="description">{product.description}</p>
              {user && <SaveButton productId={product.id} saved={saved} back={`/product/${product.id}`} />}
            </>
          )}
          <div className="chips">
            {product.tags.map((tag) => (
              <Link className="chip" key={tag} href={`/catalog?tags=${encodeURIComponent(tag)}`}>
                {tag}
              </Link>
            ))}
          </div>
        </div>
      </section>

      <Suspense fallback={<ShelfPlaceholder />}>
        <SimilarShelf productId={product.id} />
      </Suspense>

      <section className="detail-grid">
        <div>
          <h2>Specifications</h2>
          <table className="spec-table">
            <tbody>
              {Object.entries(product.specs).map(([name, value]) => (
                <tr key={name}>
                  <th scope="row">{name}</th>
                  <td>{value}</td>
                </tr>
              ))}
              <tr>
                <th scope="row">Finish</th>
                <td>{product.colorName}</td>
              </tr>
              <tr>
                <th scope="row">SKU</th>
                <td>{product.id}</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div id="reviews">
          <h2>Customer reviews</h2>
          {product.ratingCount > 0 ? (
            <div className="rating-summary">
              <div>
                <div className="rating-big">{product.ratingAvg}</div>
                <Stars value={product.starClass} />
              </div>
              <div className="rating-bars">
                {ratingBars.map((bar) => (
                  <div className="rating-bar" key={bar.stars}>
                    <span>{bar.stars}★</span>
                    <span className="track">
                      <span className="fill" style={{ width: `${bar.percent}%` }} />
                    </span>
                    <span>{bar.count}</span>
                  </div>
                ))}
              </div>
            </div>
          ) : (
            <p className="muted">No reviews yet.</p>
          )}

          {reviewEligibility === "CAN_REVIEW" && (
            <div className="panel">
              <h3>Write a review</h3>
              <form action={postReview}>
                <input type="hidden" name="productId" value={product.id} />
                <div className="field">
                  <span className="field-label" id="rating-label">
                    Your rating
                  </span>
                  <div className="star-input" role="radiogroup" aria-labelledby="rating-label">
                    {[5, 4, 3, 2, 1].map((n) => (
                      <Fragment key={n}>
                        <input type="radio" name="rating" id={`r${n}`} value={n} required />
                        <label htmlFor={`r${n}`} aria-label={`${n} stars`}>
                          ★
                        </label>
                      </Fragment>
                    ))}
                  </div>
                </div>
                <div className="field">
                  <label htmlFor="title">Title</label>
                  <input id="title" name="title" type="text" maxLength={120} required />
                </div>
                <div className="field">
                  <label htmlFor="body">Review</label>
                  <textarea id="body" name="body" maxLength={2000} required />
                </div>
                <SubmitButton className="btn small" busyText="Posting…">
                  Post review
                </SubmitButton>
              </form>
            </div>
          )}

          {reviews.items.map((review) => (
            <article className="review" key={review.id}>
              <Stars value={review.rating * 10} label={`${review.rating} out of 5 stars`} />
              <h3>{review.title}</h3>
              <p>{review.body}</p>
              <div className="byline">
                {review.authorName} · {date(review.createdAt)}
                {review.verifiedPurchase && <span className="verified"> · Verified purchase</span>}
              </div>
            </article>
          ))}
          <Pagination
            page={reviews.page}
            totalPages={reviews.totalPages}
            newer
            label="Review pages"
            href={(p) => `/product/${product.id}${p > 0 ? `?reviewPage=${p}` : ""}#reviews`}
          />
        </div>
      </section>

      <Suspense fallback={<ShelfPlaceholder />}>
        <RecommendedShelf exclude={product.id} />
      </Suspense>
    </div>
  );
}
