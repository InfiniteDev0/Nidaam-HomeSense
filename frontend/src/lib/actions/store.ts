"use server";

import { redirect } from "next/navigation";
import { ApiError, api } from "../api";
import { flash } from "../flash";
import type { Cart, Product } from "../types";
import type { FormState } from "./auth";

const text = (form: FormData, name: string) => String(form.get(name) ?? "").trim();

/** Same-site paths only. */
function back(form: FormData, fallback: string) {
  const value = text(form, "back");
  return value.startsWith("/") && !value.startsWith("//") ? value : fallback;
}

async function report(error: unknown, returnTo: string): Promise<never> {
  if (error instanceof ApiError && error.status === 401) redirect(`/login?next=${encodeURIComponent(returnTo)}`);
  await flash("error", error instanceof ApiError ? error.message : "Something went wrong. Please try again.");
  redirect(returnTo);
}

export async function addToCart(form: FormData) {
  const productId = text(form, "productId");
  const returnTo = `/product/${encodeURIComponent(productId)}`;
  try {
    const cart = await api<Cart>("/cart/items", { method: "POST", body: { productId, quantity: Number(form.get("quantity") ?? 1) } });
    const line = cart.lines.find((l) => l.product.id === productId);
    await flash("success", `${line?.product.name ?? "The item"} is in your cart.`);
  } catch (error) {
    await report(error, returnTo);
  }
  redirect("/cart");
}

export async function updateCart(form: FormData) {
  try {
    await api(`/cart/items/${encodeURIComponent(text(form, "productId"))}`, { method: "PATCH", body: { quantity: Number(form.get("quantity")) } });
  } catch (error) {
    await report(error, "/cart");
  }
  redirect("/cart");
}

export async function removeFromCart(form: FormData) {
  try {
    await api(`/cart/items/${encodeURIComponent(text(form, "productId"))}`, { method: "DELETE" });
  } catch (error) {
    await report(error, "/cart");
  }
  redirect("/cart");
}

export async function placeOrder(_: FormState, form: FormData): Promise<FormState> {
  const body = {
    shipFullName: text(form, "shipFullName"),
    shipPhone: text(form, "shipPhone"),
    shipAddress: text(form, "shipAddress"),
    shipCity: text(form, "shipCity"),
    paymentMethod: text(form, "paymentMethod") || null,
    offerCode: text(form, "offerCode") || null,
  };
  let orderNumber: string;
  try {
    orderNumber = (await api<{ orderNumber: string }>("/checkout", { method: "POST", body })).orderNumber;
  } catch (error) {
    if (error instanceof ApiError && error.status === 400) {
      return { error: error.message, fields: error.fields, values: body as Record<string, string> };
    }
    // Stock or offer problems are fixed in the cart, where the shopper can see each line.
    return report(error, "/cart");
  }
  redirect(`/orders/${orderNumber}?placed=1`);
}

export async function saveProfile(_: FormState, form: FormData): Promise<FormState> {
  const body = {
    fullName: text(form, "fullName"),
    gender: text(form, "gender") || null,
    dateOfBirth: text(form, "dateOfBirth") || null,
    maritalStatus: text(form, "maritalStatus") || null,
    phone: text(form, "phone") || null,
    addressLine: text(form, "addressLine") || null,
    city: text(form, "city") || null,
    preferredCategories: form.getAll("preferredCategories").map(String),
  };
  try {
    await api("/account", { method: "PUT", body });
  } catch (error) {
    if (error instanceof ApiError && error.status === 400) {
      return { error: error.message, fields: error.fields, values: body as Record<string, string | string[]> };
    }
    return report(error, "/profile");
  }
  await flash("success", "Your profile is up to date.");
  redirect("/profile");
}

export async function postReview(form: FormData) {
  const productId = text(form, "productId");
  const returnTo = `/product/${encodeURIComponent(productId)}#reviews`;
  try {
    await api(`/catalog/products/${encodeURIComponent(productId)}/reviews`, {
      method: "POST",
      body: { rating: Number(form.get("rating")) || null, title: text(form, "title"), body: text(form, "body") },
    });
    await flash("success", "Thanks. Your review is live.");
  } catch (error) {
    await report(error, returnTo);
  }
  redirect(returnTo);
}

export async function toggleWishlist(form: FormData) {
  const productId = text(form, "productId");
  const saved = form.get("saved") === "true";
  const returnTo = back(form, `/product/${encodeURIComponent(productId)}`);
  try {
    await api(`/wishlist/${encodeURIComponent(productId)}`, { method: saved ? "DELETE" : "PUT" });
    await flash("success", saved ? "Removed from your wishlist." : "Saved to your wishlist.");
  } catch (error) {
    await report(error, returnTo);
  }
  redirect(returnTo);
}

/** Polled by the product page so the stock line stays current. */
export async function stockLevel(productId: string) {
  try {
    return await api<{ stock: number; status: Product["stockStatus"]; label: string }>(
      `/catalog/products/${encodeURIComponent(productId)}/stock`,
      { anonymous: true },
    );
  } catch {
    return null;
  }
}
