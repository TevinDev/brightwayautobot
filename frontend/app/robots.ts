import type { MetadataRoute } from "next";

/** The Brightway app's own robots.txt. Customer websites answer with their own (see app/site/[subdomain]/robots.txt). */
export default function robots(): MetadataRoute.Robots {
  return {
    rules: [
      {
        userAgent: "*",
        allow: "/",
        // Account pages are private, and /site/ duplicates what customer hosts already serve.
        disallow: ["/admin", "/account", "/dashboard", "/website", "/brand", "/shop", "/domain", "/email", "/billing", "/enquiries", "/websites", "/pay", "/site/"],
      },
    ],
  };
}
