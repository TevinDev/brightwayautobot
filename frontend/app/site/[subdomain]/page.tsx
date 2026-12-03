import type { Metadata } from "next";
import { notFound } from "next/navigation";
import type { SiteView } from "@/lib/api";
import SiteRenderer from "@/components/site/SiteRenderer";

// Development route for published websites: /site/{address}.
// Hostname routing (address.brightwaydigital.co.za) is added with the publishing phase.

const API = process.env.NEXT_PUBLIC_API_BASE || "http://localhost:8080";

async function load(subdomain: string): Promise<SiteView | null> {
  const res = await fetch(`${API}/api/v1/public/sites/${encodeURIComponent(subdomain)}`, {
    next: { revalidate: 30 },
  });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error("We couldn't load this website.");
  return (await res.json()) as SiteView;
}

export async function generateMetadata({ params }: { params: { subdomain: string } }): Promise<Metadata> {
  const site = await load(params.subdomain).catch(() => null);
  if (!site) return { title: "Website not found" };
  return {
    title: site.business.name,
    description: site.business.description ?? `Welcome to ${site.business.name}`,
  };
}

export default async function PublishedSitePage({ params }: { params: { subdomain: string } }) {
  const site = await load(params.subdomain);
  if (!site) notFound();

  const imageUrl = (assetId: string) =>
    `${API}/api/v1/public/sites/${encodeURIComponent(site.subdomain)}/images/${assetId}`;

  return <SiteRenderer site={site} imageUrl={imageUrl} mode="live" />;
}
