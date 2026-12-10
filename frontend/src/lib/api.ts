import "server-only";
import { cookies, headers } from "next/headers";

const API_URL = process.env.API_URL ?? "http://127.0.0.1:8090";

export const TOKEN_COOKIE = "nhs_token";
export const DEVICE_COOKIE = "nhs_device";
export const VISIT_COOKIE = "nhs_visit";

export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
    public fields: Record<string, string> = {},
  ) {
    super(message);
  }
}

type Query = Record<string, string | number | boolean | string[] | null | undefined>;

type Options = {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  body?: unknown;
  /** Sent as multipart form data instead of JSON (photo uploads). */
  form?: FormData;
  query?: Query;
  /** Send no sign-in token, for calls that must look anonymous. */
  anonymous?: boolean;
  /** Use this token instead of the cookie, right after signing in. */
  token?: string;
};

function buildUrl(path: string, query?: Query) {
  const url = new URL(`/api${path}`, API_URL);
  for (const [key, value] of Object.entries(query ?? {})) {
    if (value === undefined || value === null || value === "" || value === false) continue;
    if (Array.isArray(value)) value.forEach((v) => url.searchParams.append(key, v));
    else url.searchParams.set(key, String(value));
  }
  return url;
}

export async function api<T>(path: string, options: Options = {}): Promise<T> {
  const jar = await cookies();
  const incoming = await headers();
  const token = options.anonymous ? undefined : (options.token ?? jar.get(TOKEN_COOKIE)?.value);

  let response: Response;
  try {
    response = await fetch(buildUrl(path, options.query), {
      method: options.method ?? "GET",
      cache: "no-store",
      signal: AbortSignal.timeout(options.form ? 60_000 : 10_000),
      headers: {
        Accept: "application/json",
        ...(options.body !== undefined && !options.form && { "Content-Type": "application/json" }),
        ...(token && { Authorization: `Bearer ${token}` }),
        "User-Agent": incoming.get("user-agent") ?? "homesense-web",
        "X-Visit-Id": jar.get(VISIT_COOKIE)?.value ?? "",
        "X-Device-Key": jar.get(DEVICE_COOKIE)?.value ?? "",
      },
      body: options.form ?? (options.body === undefined ? undefined : JSON.stringify(options.body)),
    });
  } catch {
    throw new ApiError(503, "The store is not responding right now. Please try again in a moment.");
  }

  if (response.status === 204) return undefined as T;
  const text = await response.text();
  const data = text ? JSON.parse(text) : undefined;
  if (!response.ok) {
    throw new ApiError(response.status, data?.message ?? `Request failed (${response.status})`, data?.fields ?? {});
  }
  return data as T;
}

/** For parts of a page that can be left out when the API cannot supply them. */
export async function optional<T>(path: string, options: Options = {}): Promise<T | null> {
  try {
    return await api<T>(path, options);
  } catch {
    return null;
  }
}
