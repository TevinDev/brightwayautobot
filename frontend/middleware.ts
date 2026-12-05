import { NextResponse, type NextRequest } from "next/server";
import { API_BASE_URL } from "@/lib/api-base";

/**
 * Host router. The Brightway app answers on its own hosts; any other host name is a customer
 * website (address.brightwaydigital.co.za or a connected domain) and is rewritten to /site/{address}.
 */
const BASE = (process.env.PLATFORM_BASE_DOMAIN || "brightwaydigital.co.za").toLowerCase();
const API = API_BASE_URL;
const PLATFORM_HOSTS = new Set(
  (process.env.PLATFORM_HOSTS || `localhost,127.0.0.1,${BASE},www.${BASE},app.${BASE}`)
    .split(",")
    .map((h) => h.trim().toLowerCase()),
);

export async function middleware(req: NextRequest) {
  const host = (req.headers.get("host") || "").toLowerCase().split(":")[0];
  // Vercel's own addresses (production, preview and per-deployment URLs) always serve the Brightway app.
  // Customer websites are never on *.vercel.app, so this cannot hide a customer site.
  if (PLATFORM_HOSTS.has(host) || host.endsWith(".vercel.app")) {
    return NextResponse.next();
  }

  let subdomain = "-"; // "-" is never a valid address, so the site page answers "not found"
  try {
    const res = await fetch(`${API}/api/v1/public/hosts/resolve?host=${encodeURIComponent(host)}`, {
      next: { revalidate: 30 },
    });
    if (res.ok) {
      subdomain = (await res.json()).subdomain;
    }
  } catch {
    /* backend unreachable: fall through to "not found" */
  }
  // Keep the path (for example /shop) so customer websites can have more than one page.
  const url = req.nextUrl.clone();
  const path = req.nextUrl.pathname === "/" ? "" : req.nextUrl.pathname;
  url.pathname = `/site/${subdomain}${path}`;
  // Pages build their links from this: on the customer's own host, links have no /site/{address} prefix.
  const headers = new Headers(req.headers);
  headers.set("x-site-base", "");
  return NextResponse.rewrite(url, { request: { headers } });
}

export const config = {
  // Everything except framework assets, the visit counter route and static images in /public.
  // Images must be skipped so the next/image optimiser can read them without being host-routed.
  matcher: ["/((?!_next/|api/|favicon.ico|.*\\.(?:jpg|jpeg|png|webp|svg|gif|ico)$).*)"],
};
