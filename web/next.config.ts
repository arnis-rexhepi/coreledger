import type { NextConfig } from "next";

// Security headers for every page. The app loads no third-party scripts, so the policy can stay strict.
const securityHeaders = [
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "X-Frame-Options", value: "DENY" },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=(), payment=()" },
  { key: "Strict-Transport-Security", value: "max-age=63072000; includeSubDomains" },
];

const nextConfig: NextConfig = {
  // A self-contained server bundle, so the Docker image needs no node_modules.
  output: "standalone",
  poweredByHeader: false,
  reactStrictMode: true,
  typedRoutes: true,
  async headers() {
    return [{ source: "/:path*", headers: securityHeaders }];
  },
  // The staff console used to live under /admin; old bookmarks still work.
  async redirects() {
    return [
      { source: "/admin", destination: "/staff", permanent: true },
      { source: "/admin/:path*", destination: "/staff/:path*", permanent: true },
    ];
  },
};

export default nextConfig;
