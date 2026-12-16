import * as React from "react";
import { SITE_NAME, SITE_URL } from "@/lib/seo";

export function JsonLdScript({ data }: { data: Record<string, unknown> }) {
  return (
    <script
      type="application/ld+json"
      dangerouslySetInnerHTML={{ __html: JSON.stringify(data).replace(/</g, "\\u003c") }}
    />
  );
}

export function SoftwareApplicationJsonLd() {
  return (
    <JsonLdScript
      data={{
        "@context": "https://schema.org",
        "@type": "SoftwareApplication",
        name: SITE_NAME,
        applicationCategory: "BusinessApplication",
        operatingSystem: "Web, Android PWA, iOS PWA",
        url: SITE_URL,
        description:
          "Multi-tenant SaaS for private self-study libraries and reading rooms in India featuring shift-based clash-free seat allocation, floating hours tracking, QR attendance, automated WhatsApp PDF receipts, and student portal PWA.",
        offers: {
          "@type": "AggregateOffer",
          priceCurrency: "INR",
          lowPrice: "59",
          highPrice: "599",
          offerCount: "12",
          availability: "https://schema.org/InStock",
        },
        featureList: [
          "Shift-based conflict-free seat allocation",
          "Floating hourly study hall membership",
          "QR Code student self-registration & attendance check-in",
          "Automated WhatsApp Business PDF fee receipts & expiry alerts",
          "Multi-branch admin & RBAC staff operator permissions",
          "9 Indian regional language UI support",
        ],
      }}
    />
  );
}

export function FaqJsonLd({
  items,
}: {
  items: Array<{ question: string; answer: string }>;
}) {
  return (
    <JsonLdScript
      data={{
        "@context": "https://schema.org",
        "@type": "FAQPage",
        mainEntity: items.map((item) => ({
          "@type": "Question",
          name: item.question,
          acceptedAnswer: {
            "@type": "Answer",
            text: item.answer,
          },
        })),
      }}
    />
  );
}

export function ArticleJsonLd({
  title,
  description,
  url,
  publishedAt,
  updatedAt,
  language,
  authorName = "LibManager Research Team",
}: {
  title: string;
  description: string;
  url: string;
  publishedAt: string;
  updatedAt: string;
  language: "en" | "hi";
  authorName?: string;
}) {
  return (
    <JsonLdScript
      data={{
        "@context": "https://schema.org",
        "@type": "Article",
        headline: title,
        description,
        inLanguage: language === "hi" ? "hi-IN" : "en-IN",
        mainEntityOfPage: url,
        datePublished: publishedAt,
        dateModified: updatedAt,
        author: {
          "@type": "Organization",
          name: authorName,
        },
        publisher: {
          "@type": "Organization",
          name: SITE_NAME,
          url: SITE_URL,
        },
      }}
    />
  );
}

export function BreadcrumbJsonLd({
  items,
}: {
  items: Array<{ name: string; url: string }>;
}) {
  return (
    <JsonLdScript
      data={{
        "@context": "https://schema.org",
        "@type": "BreadcrumbList",
        itemListElement: items.map((item, idx) => ({
          "@type": "ListItem",
          position: idx + 1,
          name: item.name,
          item: item.url,
        })),
      }}
    />
  );
}
