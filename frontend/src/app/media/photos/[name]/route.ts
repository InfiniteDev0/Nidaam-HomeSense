const API_URL = process.env.API_URL ?? "http://127.0.0.1:8090";
const PASSED_ON = ["Content-Type", "Content-Length", "Cache-Control", "Last-Modified"];

// Product photos are files the API serves. They are fetched here, without the browser's cookies, so the
// browser stays on one origin and a large cookie jar (every app on localhost shares one) cannot get the
// request refused for oversized headers.
export async function GET(_request: Request, { params }: { params: Promise<{ name: string }> }) {
  const { name } = await params;
  if (!/^[A-Za-z0-9._-]{1,120}$/.test(name)) {
    return new Response("Not found", { status: 404 });
  }
  const upstream = await fetch(new URL(`/media/photos/${encodeURIComponent(name)}`, API_URL), { cache: "no-store" }).catch(() => null);
  if (!upstream || !upstream.ok || !upstream.body) {
    return new Response("Not found", { status: upstream?.status === 404 ? 404 : 502 });
  }
  const headers = new Headers();
  for (const key of PASSED_ON) {
    const value = upstream.headers.get(key);
    if (value) headers.set(key, value);
  }
  return new Response(upstream.body, { headers });
}
