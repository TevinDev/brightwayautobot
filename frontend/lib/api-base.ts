/**
 * The backend address, from NEXT_PUBLIC_API_BASE. Common slips are fixed here because each one silently breaks
 * every request: "api.example.com" (no https://) would be treated as a path on this site, and
 * "https://api.example.com/" would produce "//api/v1/..." paths. Keep in step with apiBase() in next.config.mjs.
 */
export function normaliseApiBase(raw: string | undefined): string {
  let v = (raw ?? "").trim().replace(/^["']+|["']+$/g, "").trim();
  if (!v) return "http://localhost:8080";
  if (!/^https?:\/\//i.test(v)) {
    v = (/^(localhost|127\.0\.0\.1)(:|$)/i.test(v) ? "http://" : "https://") + v;
  }
  return v.replace(/\/+$/, "");
}

// Must be written out in full so Next.js can build the value into the browser code.
export const API_BASE_URL = normaliseApiBase(process.env.NEXT_PUBLIC_API_BASE);
