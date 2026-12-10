"use server";

import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { ApiError, TOKEN_COOKIE, api } from "../api";
import { flash } from "../flash";
import type { Session } from "../types";

export type FormState = { error?: string; fields?: Record<string, string>; values?: Record<string, string | string[]> } | undefined;

/** Only same-site paths are allowed after sign-in, so a crafted link cannot send people elsewhere. */
function safeNext(value: FormDataEntryValue | null, fallback: string) {
  const next = typeof value === "string" ? value : "";
  return next.startsWith("/") && !next.startsWith("//") ? next : fallback;
}

async function keep(session: Session) {
  (await cookies()).set(TOKEN_COOKIE, session.token, {
    httpOnly: true,
    sameSite: "lax",
    // Set COOKIE_SECURE=true when the store is served over HTTPS.
    secure: process.env.COOKIE_SECURE === "true",
    path: "/",
    maxAge: session.expiresInSeconds,
  });
}

export async function signIn(_: FormState, form: FormData): Promise<FormState> {
  const email = String(form.get("email") ?? "");
  let session: Session;
  try {
    session = await api<Session>("/auth/login", { method: "POST", anonymous: true, body: { email, password: form.get("password") } });
  } catch (error) {
    return { error: error instanceof ApiError ? error.message : "Sign-in failed. Please try again.", values: { email } };
  }
  await keep(session);
  redirect(session.user.role === "ADMIN" ? "/admin" : safeNext(form.get("next"), "/"));
}

export async function register(_: FormState, form: FormData): Promise<FormState> {
  const text = (name: string) => String(form.get(name) ?? "").trim();
  const body = {
    fullName: text("fullName"),
    email: text("email"),
    password: String(form.get("password") ?? ""),
    confirmPassword: String(form.get("confirmPassword") ?? ""),
    gender: text("gender") || null,
    dateOfBirth: text("dateOfBirth") || null,
    maritalStatus: text("maritalStatus") || null,
    city: text("city") || null,
    preferredCategories: form.getAll("preferredCategories").map(String),
  };
  let session: Session;
  try {
    session = await api<Session>("/auth/register", { method: "POST", anonymous: true, body });
  } catch (error) {
    const values = { ...body, password: "", confirmPassword: "" } as Record<string, string | string[]>;
    if (error instanceof ApiError) return { error: error.message, fields: error.fields, values };
    return { error: "We could not create your account. Please try again.", values };
  }
  await keep(session);
  await flash("success", `Welcome to Nidaam HomeSense, ${session.user.firstName}.`);
  redirect(safeNext(form.get("next"), "/"));
}

export async function signOut() {
  (await cookies()).delete(TOKEN_COOKIE);
  await flash("success", "You have signed out.");
  redirect("/");
}
