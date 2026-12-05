import type { Metadata } from "next";
import { notFound } from "next/navigation";
import ShopFront from "@/components/site/ShopFront";
import { WebsiteHeader, siteStyle } from "@/components/site/SiteRenderer";
import { loadCatalogue, loadSite, siteBase, siteImageUrl } from "@/lib/shop-public";

export async function generateMetadata({ params }: { params: { subdomain: string } }): Promise<Metadata> {
  const shop = await loadCatalogue(params.subdomain);
  return shop ? { title: `Shop | ${shop.businessName}` } : { title: "Shop not found", robots: { index: false } };
}

export default async function ShopPage({ params }: { params: { subdomain: string } }) {
  const [site, shop] = await Promise.all([loadSite(params.subdomain), loadCatalogue(params.subdomain)]);
  if (!site || !shop) notFound();
  const base = siteBase(site.subdomain);

  return (
    <div className="ws" style={siteStyle(site)}>
      <WebsiteHeader site={site} imageUrl={siteImageUrl(site.subdomain)} homeHref={base || "/"} />
      <ShopFront subdomain={site.subdomain} catalogue={shop} base={base} />
      <footer className="ws-footer">© {site.business.name}</footer>
    </div>
  );
}
