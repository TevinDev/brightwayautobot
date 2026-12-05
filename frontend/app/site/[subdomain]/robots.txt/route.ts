import { loadSite } from "@/lib/shop-public";
import { pageUrl } from "@/lib/seo";

/** robots.txt for one customer website. Paused or missing websites ask search engines to stay away. */
export async function GET(_req: Request, { params }: { params: { subdomain: string } }) {
  const site = await loadSite(params.subdomain);
  const lines = site
    ? ["User-agent: *", "Disallow: /shop/order/", "Allow: /", "", `Sitemap: ${pageUrl(site.subdomain, "/sitemap.xml")}`]
    : ["User-agent: *", "Disallow: /"];
  return new Response(lines.join("\n") + "\n", {
    headers: { "Content-Type": "text/plain; charset=utf-8", "Cache-Control": "public, max-age=3600" },
  });
}
