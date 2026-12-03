const API = process.env.NEXT_PUBLIC_API_BASE || "http://localhost:8080";

/**
 * Same-origin relay for the page-view counter. Customer sites run on many host names, so the
 * browser talks to its own host and this route forwards to the platform API (no CORS needed).
 */
export async function POST(req: Request) {
  let body: { subdomain?: unknown; path?: unknown } = {};
  try {
    body = await req.json();
  } catch {
    /* ignore malformed beacons */
  }
  if (typeof body.subdomain === "string" && body.subdomain.length <= 40) {
    await fetch(`${API}/api/v1/public/sites/${encodeURIComponent(body.subdomain)}/visit`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "User-Agent": req.headers.get("user-agent") ?? "",
        "X-Forwarded-For": req.headers.get("x-forwarded-for") ?? "",
      },
      body: JSON.stringify({ path: typeof body.path === "string" ? body.path : "/" }),
    }).catch(() => {
      /* counting must never break a page */
    });
  }
  return new Response(null, { status: 204 });
}
