import { loadCatalogue, loadSite } from "@/lib/shop-public";
import { pageUrl, xmlEscape } from "@/lib/seo";

/** sitemap.xml for one customer website (customer hosts are rewritten here by the middleware). */
export async function GET(_req: Request, { params }: { params: { subdomain: string } }) {
  const site = await loadSite(params.subdomain);
  if (!site) return new Response("Not found", { status: 404 });

  const lastmod = site.publishedAt ? new Date(site.publishedAt).toISOString() : undefined;
  const urls = [pageUrl(site.subdomain)];
  if (await loadCatalogue(site.subdomain)) urls.push(pageUrl(site.subdomain, "/shop"));

  const body =
    `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n` +
    urls
      .map((u) => `  <url><loc>${xmlEscape(u)}</loc>${lastmod ? `<lastmod>${lastmod}</lastmod>` : ""}</url>`)
      .join("\n") +
    `\n</urlset>\n`;
  return new Response(body, {
    headers: { "Content-Type": "application/xml; charset=utf-8", "Cache-Control": "public, max-age=3600" },
  });
}
