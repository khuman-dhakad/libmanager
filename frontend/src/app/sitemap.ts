import type { MetadataRoute } from "next";
import { getAllGuides } from "@/lib/guides";
import { SITE_URL } from "@/lib/seo";

export default function sitemap(): MetadataRoute.Sitemap {
  const staticPaths = [
    { path: "", priority: 1.0, changeFrequency: "weekly" as const },
    { path: "/pricing", priority: 0.9, changeFrequency: "weekly" as const },
    { path: "/profit-calculator", priority: 0.9, changeFrequency: "monthly" as const },
    { path: "/compare", priority: 0.85, changeFrequency: "monthly" as const },
    { path: "/blog", priority: 0.85, changeFrequency: "weekly" as const },
    { path: "/privacy-policy", priority: 0.4, changeFrequency: "yearly" as const },
    { path: "/terms-of-service", priority: 0.4, changeFrequency: "yearly" as const },
    { path: "/dpa", priority: 0.4, changeFrequency: "yearly" as const },
    { path: "/cookie-policy", priority: 0.3, changeFrequency: "yearly" as const },
  ];

  const staticEntries: MetadataRoute.Sitemap = staticPaths.map((entry) => ({
    url: `${SITE_URL}${entry.path}`,
    lastModified: new Date("2026-12-13T00:00:00Z"),
    changeFrequency: entry.changeFrequency,
    priority: entry.priority,
  }));

  const guideEntries: MetadataRoute.Sitemap = getAllGuides().map((g) => {
    const parsed = new Date(g.frontmatter.updatedAt);
    return {
      url: `${SITE_URL}/guides/${g.frontmatter.slug}`,
      lastModified: Number.isNaN(parsed.getTime()) ? new Date("2026-12-13T00:00:00Z") : parsed,
      changeFrequency: "monthly",
      priority: 0.8,
    };
  });

  return [...staticEntries, ...guideEntries];
}
