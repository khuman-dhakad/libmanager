import type { Metadata } from "next";
import { canonicalUrl } from "@/lib/seo";
import { getAllGuides } from "@/lib/guides";
import { BreadcrumbJsonLd } from "@/components/seo/JsonLd";
import { BlogIndexClient } from "@/components/blog/BlogIndexClient";

export const metadata: Metadata = {
  title: "Blog & Guides (English & हिन्दी) — Study Library Operations",
  description:
    "In-depth operational guides in English and Hindi for Indian study library owners: startup budget, shift seat mapping, AC electricity bill calculation, and WhatsApp fee collection.",
  keywords: [
    "study library management india",
    "reading room software",
    "shift seat management",
    "whatsapp library fee reminder",
    "library ac electricity cost",
  ],
  alternates: { canonical: canonicalUrl("/blog") },
};

export default function BlogIndexPage() {
  const guides = getAllGuides().map((g) => ({
    slug: g.frontmatter.slug,
    title: g.frontmatter.title,
    description: g.frontmatter.description,
    category: g.frontmatter.category,
    language: g.frontmatter.language,
    publishedAt: g.frontmatter.publishedAt,
    readingTimeMinutes: g.readingTimeMinutes,
  }));

  return (
    <div className="bg-slate-50 py-12">
      <BreadcrumbJsonLd
        items={[
          { name: "Home", url: canonicalUrl("/") },
          { name: "Blog & Guides", url: canonicalUrl("/blog") },
        ]}
      />

      <div className="mx-auto max-w-6xl px-4 sm:px-6 space-y-8">
        <div className="max-w-3xl">
          <h1 className="text-3xl font-bold tracking-tight text-slate-900 sm:text-4xl">
            Study Library Playbooks &amp; Growth Guides (English &amp; हिन्दी)
          </h1>
          <p className="mt-3 text-base text-slate-600">
            Field-tested templates for seat density, overnight shift stacking, AC power bills, QR
            attendance, and polite WhatsApp fee recovery.
          </p>
        </div>

        <BlogIndexClient guides={guides} />
      </div>
    </div>
  );
}
