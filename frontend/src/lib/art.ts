import { SHAPES } from "./art-shapes";

const HEX = /^[0-9a-fA-F]{6}$/;
const FRAME = (body: string) =>
  `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 300"><rect width="400" height="228" fill="#EFE7D8"/><rect y="228" width="400" height="72" fill="#E2D6C1"/><ellipse cx="200" cy="246" rx="150" ry="9" fill="#2A241B" opacity=".12"/>${body}</svg>`;

function shade(hex: string, factor: number) {
  const value = parseInt(hex, 16);
  const channel = (shift: number) => Math.max(0, Math.min(255, Math.round(((value >> shift) & 0xff) * factor)));
  return [16, 8, 0].map((shift) => channel(shift).toString(16).padStart(2, "0")).join("").toUpperCase();
}

/** Colours a furniture line drawing with a product's own finish. */
export function drawArt(type: string, main: string, accent: string) {
  const m = HEX.test(main) ? main : "C8A06E";
  const a = HEX.test(accent) ? accent : "8F6B42";
  const shape = SHAPES[type] ?? SHAPES.generic;
  return FRAME(
    shape
      .replaceAll("{{M}}", `#${m}`)
      .replaceAll("{{A}}", `#${a}`)
      .replaceAll("{{D}}", `#${shade(m, 0.78)}`)
      .replaceAll("{{L}}", `#${shade(m, 1.14)}`),
  );
}

export function artUrl(type: string, main: string, accent: string) {
  return `/media/art/${encodeURIComponent(type || "generic")}?m=${main.replace("#", "")}&a=${accent.replace("#", "")}`;
}

export function photoUrl(name: string) {
  return `/media/photos/${encodeURIComponent(name)}`;
}

/** The product's cover photo when it has one, otherwise its drawing. */
export function productArt(product: { type: string; artMain: string; artAccent: string; photos?: string[] }) {
  return product.photos?.length ? photoUrl(product.photos[0]) : artUrl(product.type, product.artMain, product.artAccent);
}
