import "server-only";
import { cookies } from "next/headers";

export type Flash = { kind: "success" | "error"; text: string };

const COOKIE = "nhs_flash";

/** A one-time message shown on the next page, the same way a form post used to redirect with a notice. */
export async function flash(kind: Flash["kind"], text: string) {
  const jar = await cookies();
  // Readable by the page script so it can clear the message once shown.
  jar.set(COOKIE, encodeURIComponent(JSON.stringify({ kind, text })), { path: "/", maxAge: 30, sameSite: "lax", httpOnly: false });
}

export async function readFlash(): Promise<Flash | null> {
  const raw = (await cookies()).get(COOKIE)?.value;
  if (!raw) return null;
  try {
    const value = JSON.parse(decodeURIComponent(raw));
    return value && typeof value.text === "string" ? value : null;
  } catch {
    return null;
  }
}
