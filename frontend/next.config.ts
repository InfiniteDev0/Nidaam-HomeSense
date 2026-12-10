import type { NextConfig } from "next";

const dev = process.env.NODE_ENV !== "production";

// Next injects small inline scripts to hydrate pages, hence 'unsafe-inline'. Dev mode also needs eval for fast refresh.
const contentSecurityPolicy = [
  "default-src 'self'",
  "img-src 'self' data:",
  "style-src 'self' 'unsafe-inline'",
  `script-src 'self' 'unsafe-inline'${dev ? " 'unsafe-eval'" : ""}`,
  "connect-src 'self'",
  "object-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join("; ");

const nextConfig: NextConfig = {
  // A self-contained server in .next/standalone, which `manage.py package` ships as the compiled storefront.
  output: "standalone",
  poweredByHeader: false,
  // Keep `next dev` from writing helper files into the project.
  agentRules: false,
  experimental: {
    // Product photos are posted to a server action before they go on to the API.
    serverActions: { bodySizeLimit: "40mb" },
  },
  // Product photos reach the browser through src/app/media/photos/[name]/route.ts.
  async headers() {
    return [
      {
        source: "/:path*",
        headers: [
          { key: "Content-Security-Policy", value: contentSecurityPolicy },
          { key: "X-Content-Type-Options", value: "nosniff" },
          { key: "X-Frame-Options", value: "DENY" },
          { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
        ],
      },
    ];
  },
};

export default nextConfig;
