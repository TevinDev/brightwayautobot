import type { Metadata } from "next";
import { notFound } from "next/navigation";
import type { SiteView } from "@/lib/api";
import SiteRenderer from "@/components/site/SiteRenderer";
import VisitBeacon from "@/components/site/VisitBeacon";
import { loadCatalogue, siteBase } from "@/lib/shop-public";
import { describe, localBusinessJsonLd, pageTitle, pageUrl, previewImage, requestOrigin } from "@/lib/seo";

// Published websites. Reached through the host router (middleware) for real addresses,
// and directly at /site/{address} during development.

const API = process.env.NEXT_PUBLIC_API_BASE || "http://localhost:8080";

type Loaded = { kind: "ok"; site: SiteView } | { kind: "paused" } | { kind: "missing" };

async function load(subdomain: string): Promise<Loaded> {
  const res = await fetch(`${API}/api/v1/public/sites/${encodeURIComponent(subdomain)}`, {
    next: { revalidate: 30 },
  });
  if (res.status === 404) return { kind: "missing" };
  if (res.status === 503) return { kind: "paused" };
  if (!res.ok) throw new Error("We couldn't load this website.");
  return { kind: "ok", site: (await res.json()) as SiteView };
}

export async function generateMetadata({ params }: { params: { subdomain: string } }): Promise<Metadata> {
  const loaded = await load(params.subdomain).catch(() => ({ kind: "missing" }) as Loaded);
  if (loaded.kind === "paused") return { title: "Temporarily unavailable", robots: { index: false } };
  if (loaded.kind !== "ok") return { title: "Website not found", robots: { index: false } };
  const site = loaded.site;
  const title = pageTitle(site);
  const description = describe(site);
  const url = pageUrl(site.subdomain);
  const image = previewImage(site);
  return {
    metadataBase: new URL(requestOrigin()),
    title,
    description,
    alternates: { canonical: url },
    openGraph: {
      type: "website",
      siteName: site.business.name,
      title,
      description,
      url,
      locale: "en_ZA",
      ...(image ? { images: [{ url: image }] } : {}),
    },
    twitter: { card: image ? "summary_large_image" : "summary", title, description, ...(image ? { images: [image] } : {}) },
  };
}

export default async function PublishedSitePage({ params }: { params: { subdomain: string } }) {
  // If the backend can't be reached (or answers with an error), show the "temporarily unavailable"
  // page instead of crashing the whole request with a server-side exception.
  const loaded = await load(params.subdomain).catch((e: unknown) => {
    console.error(`Could not load site "${params.subdomain}" from ${API}:`, e);
    return { kind: "paused" } as Loaded;
  });
  if (loaded.kind === "missing") notFound();

  if (loaded.kind === "paused") {
    return (
      <div style={{ textAlign: "center", padding: "80px 20px", fontFamily: "Arial, sans-serif" }}>
        <h1>This website is temporarily unavailable</h1>
        <p>Please check back soon.</p>
      </div>
    );
  }

  const site = loaded.site;
  const imageUrl = (assetId: string) =>
    `${API}/api/v1/public/sites/${encodeURIComponent(site.subdomain)}/images/${assetId}`;
  const shop = await loadCatalogue(site.subdomain);
  const shopHref = shop ? `${siteBase(site.subdomain)}/shop` : undefined;

  return (
    <>
      <script
        type="application/ld+json"
        // Built from the owner's facts with "<" escaped, so it cannot break out of the tag.
        dangerouslySetInnerHTML={{ __html: localBusinessJsonLd(site, pageUrl(site.subdomain)) }}
      />
      <SiteRenderer site={site} imageUrl={imageUrl} mode="live" shopHref={shopHref} />
      <VisitBeacon subdomain={site.subdomain} />
    </>
  );
}
