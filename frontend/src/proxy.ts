import { NextResponse, type NextRequest } from "next/server";

const PRIVATE = ["/cart", "/checkout", "/orders", "/profile", "/wishlist", "/admin"];
const VISIT_MINUTES = 30;

function randomHex(bytes: number) {
  return Array.from(crypto.getRandomValues(new Uint8Array(bytes)), (b) => b.toString(16).padStart(2, "0")).join("");
}

export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;

  // A quick check only: pages still confirm the token and the role with the API.
  if (PRIVATE.some((path) => pathname === path || pathname.startsWith(`${path}/`)) && !request.cookies.has("nhs_token")) {
    const login = new URL("/login", request.url);
    login.searchParams.set("next", pathname + search);
    return NextResponse.redirect(login);
  }

  // The device key lets the API count the devices a customer uses; the visit id groups clicks into sessions.
  const device = request.cookies.get("nhs_device")?.value ?? randomHex(16);
  const visit = request.cookies.get("nhs_visit")?.value ?? `v-${randomHex(8)}`;
  request.cookies.set("nhs_device", device);
  request.cookies.set("nhs_visit", visit);

  const response = NextResponse.next({ request });
  const secure = request.nextUrl.protocol === "https:";
  response.cookies.set("nhs_device", device, { httpOnly: true, sameSite: "lax", secure, path: "/", maxAge: 60 * 60 * 24 * 730 });
  response.cookies.set("nhs_visit", visit, { httpOnly: true, sameSite: "lax", secure, path: "/", maxAge: 60 * VISIT_MINUTES });
  return response;
}

export const config = {
  matcher: ["/((?!_next/|media/|images/|favicon).*)"],
};
