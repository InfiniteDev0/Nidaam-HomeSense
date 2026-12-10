import { toggleWishlist } from "@/lib/actions/store";

/** Adds or removes a product from the wishlist, then returns to the page it was pressed on. */
export function SaveButton({ productId, saved, back, compact = false }: { productId: string; saved: boolean; back: string; compact?: boolean }) {
  return (
    <form action={toggleWishlist}>
      <input type="hidden" name="productId" value={productId} />
      <input type="hidden" name="saved" value={String(saved)} />
      <input type="hidden" name="back" value={back} />
      <button type="submit" className={`save-btn${saved ? " saved" : ""}`} aria-pressed={saved} aria-label={saved ? "Remove from wishlist" : "Save to wishlist"}>
        <span className="heart" aria-hidden="true">
          {saved ? "♥" : "♡"}
        </span>
        {!compact && (saved ? "Saved" : "Save")}
      </button>
    </form>
  );
}
