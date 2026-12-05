// Same clean-up as normaliseApiBase() in lib/api-base.ts: a missing https:// or a trailing slash would otherwise
// break every API call and leave the backend out of the security policy below.
function apiBase(raw) {
  let v = (raw ?? "").trim().replace(/^["']+|["']+$/g, "").trim();
  if (!v) return "http://localhost:8080";
  if (!/^https?:\/\//i.test(v)) {
    v = (/^(localhost|127\.0\.0\.1)(:|$)/i.test(v) ? "http://" : "https://") + v;
  }
  return v.replace(/\/+$/, "");
}
const api = apiBase(process.env.NEXT_PUBLIC_API_BASE);
const isProd = process.env.NODE_ENV === "production";
let apiOrigin = api;
try {
  apiOrigin = new URL(api).origin;
} catch {
  /* keep the raw value */
}

// Tawk.to live chat. Its domains are only allowed when the chat is configured.
const tawkOn = Boolean(process.env.NEXT_PUBLIC_TAWK_PROPERTY_ID && process.env.NEXT_PUBLIC_TAWK_WIDGET_ID);
const tawk = {
  script: tawkOn ? " https://embed.tawk.to https://*.tawk.to https://cdn.jsdelivr.net" : "",
  style: tawkOn ? " https://*.tawk.to https://cdn.jsdelivr.net https://fonts.googleapis.com" : "",
  img: tawkOn ? " https://*.tawk.to https://*.cloudfront.net" : "",
  font: tawkOn ? " https://*.tawk.to https://fonts.gstatic.com" : "",
  connect: tawkOn ? " https://*.tawk.to wss://*.tawk.to" : "",
  frame: tawkOn ? " https://*.tawk.to" : "",
};

// Next.js needs inline scripts for its own bootstrap, so script-src allows 'unsafe-inline'.
// Everything else is locked to this site and the API.
const csp = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline'${isProd ? "" : " 'unsafe-eval'"}${tawk.script}`,
  `style-src 'self' 'unsafe-inline'${tawk.style}`,
  `img-src 'self' data: blob: ${apiOrigin}${tawk.img}`,
  `font-src 'self' data:${tawk.font}`,
  `connect-src 'self' ${apiOrigin}${tawk.connect}`,
  `frame-src 'self'${tawk.frame}`,
  "object-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'self'",
].join("; ");

const securityHeaders = [
  { key: "Content-Security-Policy", value: csp },
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "X-Frame-Options", value: "SAMEORIGIN" },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=(), payment=()" },
  // Browsers ignore HSTS over plain HTTP, so this only takes effect behind HTTPS.
  { key: "Strict-Transport-Security", value: "max-age=31536000; includeSubDomains" },
];

/** @type {import('next').NextConfig} */
const nextConfig = {
  poweredByHeader: false,
  // The Docker image sets NEXT_OUTPUT=standalone for a small runtime. Local `npm start` is unaffected.
  output: process.env.NEXT_OUTPUT === "standalone" ? "standalone" : undefined,
  async headers() {
    return [{ source: "/:path*", headers: securityHeaders }];
  },
};
export default nextConfig;
