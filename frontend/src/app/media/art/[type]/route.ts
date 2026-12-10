import { drawArt } from "@/lib/art";

export async function GET(request: Request, { params }: { params: Promise<{ type: string }> }) {
  const { type } = await params;
  const query = new URL(request.url).searchParams;
  const safeType = /^[a-z-]{2,30}$/.test(type) ? type : "generic";
  return new Response(drawArt(safeType, query.get("m") ?? "", query.get("a") ?? ""), {
    headers: {
      "Content-Type": "image/svg+xml",
      "Cache-Control": "public, max-age=2592000, immutable",
    },
  });
}
