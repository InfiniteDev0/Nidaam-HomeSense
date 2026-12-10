"use server";

import { redirect } from "next/navigation";
import { ApiError, api } from "../api";
import { flash } from "../flash";
import type { Product, RetrainStatus } from "../types";
import type { FormState } from "./auth";

const text = (form: FormData, name: string) => String(form.get(name) ?? "").trim();
const numeric = (form: FormData, name: string) => {
  const value = text(form, name);
  return value === "" ? null : Number(value);
};

async function report(error: unknown, returnTo: string): Promise<never> {
  if (error instanceof ApiError && error.status === 401) redirect("/login?next=/admin");
  await flash("error", error instanceof ApiError ? error.message : "Something went wrong. Please try again.");
  redirect(returnTo);
}

/** The churn list filters, carried through each form so the admin lands back on the same view. */
function churnFilter(form: FormData) {
  const query = new URLSearchParams();
  for (const name of ["risk", "minPercent", "search"]) {
    const value = text(form, name);
    if (value) query.set(name, value);
  }
  if (form.get("activeOnly") === "true") query.set("activeOnly", "true");
  return query;
}

export async function scoreNow() {
  try {
    const result = await api<{ message: string }>("/admin/churn/score", { method: "POST" });
    await flash("success", result.message);
  } catch (error) {
    await report(error, "/admin/churn");
  }
  redirect("/admin/churn");
}

export async function launchCampaign(form: FormData) {
  const filter = churnFilter(form);
  const returnTo = `/admin/churn${filter.size ? `?${filter}` : ""}`;
  const body = {
    campaign: { name: text(form, "name"), discountPercent: numeric(form, "discountPercent"), message: text(form, "message"), validDays: numeric(form, "validDays") },
    selected: form.getAll("selected").map(Number),
    allMatching: form.get("allMatching") === "true",
    risk: text(form, "risk") || null,
    minPercent: numeric(form, "minPercent"),
    search: text(form, "search") || null,
    activeOnly: form.get("activeOnly") === "true",
  };
  try {
    const result = await api<{ sent: number; skipped: number }>("/admin/churn/campaigns", { method: "POST", body });
    let message = `Discount alert sent to ${result.sent} ${result.sent === 1 ? "customer" : "customers"}.`;
    if (result.skipped > 0) message += ` Skipped ${result.skipped} who received an offer recently.`;
    await flash(result.sent > 0 ? "success" : "error", message);
  } catch (error) {
    await report(error, returnTo);
  }
  redirect(returnTo);
}

export async function saveAutomation(form: FormData) {
  try {
    await api("/admin/churn/automation", {
      method: "PUT",
      body: {
        enabled: form.get("enabled") === "true",
        highDiscount: numeric(form, "highDiscount"),
        mediumDiscount: numeric(form, "mediumDiscount"),
        validDays: numeric(form, "validDays"),
        cooldownDays: numeric(form, "cooldownDays"),
      },
    });
    await flash("success", "Automation settings saved. They apply from the next scoring run.");
  } catch (error) {
    if (error instanceof ApiError && error.status === 400) {
      await flash("error", "Check the automation values: discounts run 0 to 60%, offers 1 to 90 days, and the gap 1 to 365 days.");
      redirect("/admin/churn");
    }
    await report(error, "/admin/churn");
  }
  redirect("/admin/churn");
}

export async function saveProduct(_: FormState, form: FormData): Promise<FormState> {
  const id = text(form, "id");
  const body = {
    name: text(form, "name"),
    typeCode: text(form, "typeCode"),
    style: text(form, "style"),
    material: text(form, "material"),
    colorName: text(form, "colorName"),
    artMain: text(form, "artMain"),
    artAccent: text(form, "artAccent"),
    description: text(form, "description"),
    tags: text(form, "tags"),
    price: numeric(form, "price"),
    stock: numeric(form, "stock"),
    lowStockThreshold: numeric(form, "lowStockThreshold"),
    specs: String(form.get("specs") ?? ""),
    active: form.get("active") === "on",
  };
  let saved: Product;
  try {
    saved = await api<Product>(id ? `/admin/products/${encodeURIComponent(id)}` : "/admin/products", { method: id ? "PUT" : "POST", body });
  } catch (error) {
    if (error instanceof ApiError && error.status === 400) {
      const values = Object.fromEntries(Object.entries(body).map(([k, v]) => [k, v == null ? "" : String(v)]));
      return { error: error.message, fields: error.fields, values };
    }
    return report(error, "/admin/products");
  }
  await flash("success", id ? `Saved changes to ${saved.name}.` : `${saved.name} was added to the catalogue as ${saved.id}.`);
  redirect("/admin/products");
}

export async function addPhotos(form: FormData) {
  const id = text(form, "id");
  const returnTo = `/admin/products/${encodeURIComponent(id)}/edit`;
  const files = form.getAll("files").filter((file): file is File => file instanceof File && file.size > 0);
  const upload = new FormData();
  files.forEach((file) => upload.append("files", file, file.name));
  try {
    await api(`/admin/products/${encodeURIComponent(id)}/photos`, { method: "POST", form: upload });
    await flash("success", files.length === 1 ? "Photo added." : `${files.length} photos added.`);
  } catch (error) {
    await report(error, returnTo);
  }
  redirect(returnTo);
}

export async function coverPhoto(form: FormData) {
  await photoChange(form, "PUT", "/cover", "Cover photo changed.");
}

export async function removePhoto(form: FormData) {
  await photoChange(form, "DELETE", "", "Photo removed.");
}

async function photoChange(form: FormData, method: "PUT" | "DELETE", suffix: string, done: string) {
  const id = text(form, "id");
  const returnTo = `/admin/products/${encodeURIComponent(id)}/edit`;
  try {
    await api(`/admin/products/${encodeURIComponent(id)}/photos/${encodeURIComponent(text(form, "name"))}${suffix}`, { method });
    await flash("success", done);
  } catch (error) {
    await report(error, returnTo);
  }
  redirect(returnTo);
}

export async function setStock(form: FormData) {
  const id = text(form, "id");
  const query = text(form, "returnQuery");
  const returnTo = `/admin/products${/^[\w=&%.+-]*$/.test(query) && query ? `?${query}` : ""}`;
  try {
    const product = await api<Product>(`/admin/products/${encodeURIComponent(id)}/stock`, { method: "PUT", body: { stock: Math.max(0, Number(form.get("stock")) || 0) } });
    await flash("success", `Stock for ${product.id} set to ${product.stock}.`);
  } catch (error) {
    await report(error, returnTo);
  }
  redirect(returnTo);
}

export async function changeOrderStatus(form: FormData) {
  const number = text(form, "orderNumber");
  const status = text(form, "status");
  const returnTo = `/admin/orders/${encodeURIComponent(number)}`;
  try {
    await api(`/admin/orders/${encodeURIComponent(number)}`, { method: "PATCH", body: { status } });
    await flash("success", status === "DELIVERED" ? `Order ${number} marked as delivered.` : `Order ${number} cancelled. Stock and payment were returned.`);
  } catch (error) {
    await report(error, returnTo);
  }
  redirect(returnTo);
}

export async function startRetrain(): Promise<RetrainStatus> {
  try {
    return await api<RetrainStatus>("/admin/models/retrain", { method: "POST" });
  } catch (error) {
    if (error instanceof ApiError && error.status === 409) return { state: "running", started_at: null, finished_at: null, error: null };
    return { state: "failed", started_at: null, finished_at: null, error: "The ML service could not be reached." };
  }
}

export async function retrainStatus(): Promise<RetrainStatus> {
  try {
    return await api<RetrainStatus>("/admin/models/retrain");
  } catch {
    return { state: "failed", started_at: null, finished_at: null, error: "The ML service could not be reached." };
  }
}
