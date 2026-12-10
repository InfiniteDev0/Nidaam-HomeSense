import "server-only";
import { cache } from "react";
import { cookies } from "next/headers";
import { notFound, redirect } from "next/navigation";
import { ApiError, TOKEN_COOKIE, api } from "./api";
import type { Me } from "./types";

/** The signed-in user for this request, asked once and shared by the page and its header. */
export const currentUser = cache(async (): Promise<Me | null> => {
  const jar = await cookies();
  if (!jar.has(TOKEN_COOKIE)) return null;
  try {
    return await api<Me>("/auth/me");
  } catch (error) {
    if (error instanceof ApiError && (error.status === 401 || error.status === 403)) return null;
    throw error;
  }
});

export async function requireCustomer(returnTo: string): Promise<Me> {
  const user = await currentUser();
  if (!user) redirect(`/login?next=${encodeURIComponent(returnTo)}`);
  if (user.role !== "CUSTOMER") redirect("/admin");
  return user;
}

export async function requireAdmin(): Promise<Me> {
  const user = await currentUser();
  if (!user) redirect("/login?next=/admin");
  if (user.role !== "ADMIN") notFound();
  return user;
}
