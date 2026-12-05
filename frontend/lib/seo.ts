// Server-only helpers for search engine and link-preview data on customer websites.
import { headers } from "next/headers";
import type { SectionView, SiteView } from "./api";
import { siteBase } from "./shop-public";
import { API } from "./shop-types";

/** The address visitors used to reach this page (customer host or platform host), with its scheme. */
export function requestOrigin(): string {
  const h = headers();
  const host = (h.get("x-forwarded-host") || h.get("host") || "localhost").split(",")[0].trim();
  const local = /^(localhost|127\.0\.0\.1)(:\d+)?$/.test(host);
  const proto = (h.get("x-forwarded-proto") || (local ? "http" : "https")).split(",")[0].trim();
  return `${proto === "http" && !local ? "https" : proto}://${host}`;
}

/** Full public URL of a page on this customer website. path is "" for the home page or e.g. "/shop". */
export function pageUrl(subdomain: string, path = ""): string {
  return `${requestOrigin()}${siteBase(subdomain)}${path}`;
}

/** The owner's own description, or a plain sentence built from facts they entered. */
export function describe(site: SiteView): string {
  const b = site.business;
  const own = b.description?.replace(/\s+/g, " ").trim();
  if (own) return own.length > 300 ? `${own.slice(0, 297).trimEnd()}…` : own;
  const where = b.areaServed ? ` in ${b.areaServed}` : "";
  const how = b.whatsapp || b.phone ? " Call or WhatsApp us" : " Get in touch";
  return `${b.name}${where}.${how} to find out more.`;
}

export function pageTitle(site: SiteView): string {
  const b = site.business;
  return b.areaServed ? `${b.name} | ${b.areaServed}` : b.name;
}

/** A picture for link previews: the main banner picture, otherwise the logo. */
export function previewImage(site: SiteView): string | undefined {
  const hero = (site.pages[0]?.sections ?? []).find((s: SectionView) => s.type === "HERO" && s.visible);
  const heroId = hero && typeof hero.content.imageAssetId === "string" ? hero.content.imageAssetId : undefined;
  const id = heroId || site.brand?.logoAssetId;
  return id ? `${API}/api/v1/public/sites/${encodeURIComponent(site.subdomain)}/images/${id}` : undefined;
}

/** Structured data so Google can show the business as a local business. Only facts the owner entered. */
export function localBusinessJsonLd(site: SiteView, url: string): string {
  const b = site.business;
  const data: Record<string, unknown> = {
    "@context": "https://schema.org",
    "@type": "LocalBusiness",
    name: b.name,
    url,
    description: describe(site),
  };
  if (b.phone) data.telephone = b.phone;
  if (b.email) data.email = b.email;
  if (b.areaServed) data.areaServed = b.areaServed;
  const image = previewImage(site);
  if (image) data.image = image;
  // "<" is escaped so the data can never close the script tag.
  return JSON.stringify(data).replace(/</g, "\\u003c");
}

export function xmlEscape(value: string): string {
  return value
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;");
}
