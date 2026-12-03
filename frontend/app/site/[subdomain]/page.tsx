import type { Metadata } from "next";
import { notFound } from "next/navigation";
import type { SiteView } from "@/lib/api";
import SiteRenderer from "@/components/site/SiteRenderer";
import VisitBeacon from "@/components/site/VisitBeacon";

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
  return {
    title: loaded.site.business.name,
    description: loaded.site.business.description ?? `Welcome to ${loaded.site.business.name}`,
  };
}

export default async function PublishedSitePage({ params }: { params: { subdomain: string } }) {
  const loaded = await load(params.subdomain);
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

  return (
    <>
      <SiteRenderer site={site} imageUrl={imageUrl} mode="live" />
      <VisitBeacon subdomain={site.subdomain} />
    </>
  );
}
