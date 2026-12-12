import type { MetadataRoute } from "next";
import { SITE_URL } from "@/lib/seo";

export default function robots(): MetadataRoute.Robots {
  return {
    rules: [
      {
        userAgent: "*",
        allow: [
          "/",
          "/pricing",
          "/profit-calculator",
          "/compare",
          "/blog",
          "/guides/",
          "/privacy-policy",
          "/terms-of-service",
          "/dpa",
          "/cookie-policy",
        ],
        disallow: ["/dashboard/", "/student", "/join/", "/login", "/api/"],
      },
    ],
    sitemap: `${SITE_URL}/sitemap.xml`,
    host: SITE_URL,
  };
}
