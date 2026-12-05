// Server-only helpers for the public shop on customer websites.

import { headers } from "next/headers";
import type { SiteView } from "./api";
import { API, type Catalogue, type Confirmation } from "./shop-types";

/** The published website (for its brand and header), or null when it isn't available. */
export async function loadSite(subdomain: string): Promise<SiteView | null> {
  try {
    const res = await fetch(`${API}/api/v1/public/sites/${encodeURIComponent(subdomain)}`, { next: { revalidate: 30 } });
    return res.ok ? ((await res.json()) as SiteView) : null;
  } catch {
    return null;
  }
}

export function siteImageUrl(subdomain: string) {
  return (assetId: string) => `${API}/api/v1/public/sites/${encodeURIComponent(subdomain)}/images/${assetId}`;
}

/** The open shop, or null when it is closed, missing or unreachable. */
export async function loadCatalogue(subdomain: string): Promise<Catalogue | null> {
  try {
    const res = await fetch(`${API}/api/v1/public/shops/${encodeURIComponent(subdomain)}`, { next: { revalidate: 30 } });
    return res.ok ? ((await res.json()) as Catalogue) : null;
  } catch {
    return null;
  }
}

/** Never cached: the page shows bank details. */
export async function loadConfirmation(subdomain: string, token: string): Promise<Confirmation | null> {
  const res = await fetch(
    `${API}/api/v1/public/shops/${encodeURIComponent(subdomain)}/orders/${encodeURIComponent(token)}`,
    { cache: "no-store" },
  );
  return res.ok ? ((await res.json()) as Confirmation) : null;
}

/**
 * Link prefix for a customer website. On the customer's own host the middleware sets x-site-base to ""
 * (links like /shop); when the page is opened directly at /site/{address} the prefix is /site/{address}.
 */
export function siteBase(subdomain: string): string {
  const fromRouter = headers().get("x-site-base");
  return fromRouter === null ? `/site/${subdomain}` : fromRouter;
}
