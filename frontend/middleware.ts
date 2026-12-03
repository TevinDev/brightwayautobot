import { NextResponse, type NextRequest } from "next/server";

/**
 * Host router. The Brightway app answers on its own hosts; any other host name is a customer
 * website (address.brightwaydigital.co.za or a connected domain) and is rewritten to /site/{address}.
 */
const BASE = (process.env.PLATFORM_BASE_DOMAIN || "brightwaydigital.co.za").toLowerCase();
const API = process.env.NEXT_PUBLIC_API_BASE || "http://localhost:8080";
const PLATFORM_HOSTS = new Set(
  (process.env.PLATFORM_HOSTS || `localhost,127.0.0.1,${BASE},www.${BASE},app.${BASE}`)
    .split(",")
    .map((h) => h.trim().toLowerCase()),
);

export async function middleware(req: NextRequest) {
  const host = (req.headers.get("host") || "").toLowerCase().split(":")[0];
  if (PLATFORM_HOSTS.has(host)) {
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
  const url = req.nextUrl.clone();
  url.pathname = `/site/${subdomain}`;
  return NextResponse.rewrite(url);
}

export const config = {
  // Everything except framework assets and the visit counter route.
  matcher: ["/((?!_next/|api/|favicon.ico).*)"],
};
