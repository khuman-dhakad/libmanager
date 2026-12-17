import { ImageResponse } from "next/og";
import { getGuideBySlug } from "@/lib/guides";

export const alt = "LibManager Study Library Playbook";
export const size = { width: 1200, height: 630 };
export const contentType = "image/png";

export default async function GuideOpenGraphImage({
  params,
}: {
  params: Promise<{ slug: string }>;
}) {
  const { slug } = await params;
  const guide = getGuideBySlug(slug);
  const rawTitle = guide?.frontmatter.title ?? "LibManager Study Library Playbook";
  const hasNonLatin = /[^\x20-\x7E\u2013\u2014]/.test(rawTitle);
  const title = hasNonLatin
    ? guide?.frontmatter.slug
        .split("-")
        .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
        .join(" ") ?? "LibManager Study Library Playbook"
    : rawTitle;
  const rawCategory = guide?.frontmatter.category ?? "Reading Room Guide";
  const category = /[^\x20-\x7E]/.test(rawCategory) ? "Reading Room Guide" : rawCategory;

  return new ImageResponse(
    (
      <div
        style={{
          height: "100%",
          width: "100%",
          display: "flex",
          flexDirection: "column",
          justifyContent: "space-between",
          backgroundColor: "#ffffff",
          border: "16px solid #eff6ff",
          padding: "56px",
        }}
      >
        <div style={{ display: "flex", alignItems: "center", justifyContent: "space-between" }}>
          <div style={{ fontSize: "26px", fontWeight: 800, color: "#1d4ed8" }}>
            LibManager Playbooks
          </div>
          <div
            style={{
              borderRadius: "999px",
              backgroundColor: "#dbeafe",
              color: "#1e40af",
              padding: "8px 20px",
              fontSize: "20px",
              fontWeight: 700,
            }}
          >
            {category}
          </div>
        </div>

        <div style={{ fontSize: "48px", fontWeight: 800, color: "#0f172a", lineHeight: 1.2 }}>
          {title}
        </div>

        <div
          style={{
            display: "flex",
            justifyContent: "space-between",
            fontSize: "22px",
            color: "#475569",
            borderTop: "2px solid #e2e8f0",
            paddingTop: "20px",
          }}
        >
          <span>Self-Study Library Software India</span>
          <span style={{ color: "#059669", fontWeight: 700 }}>30-Day Free Pro Trial</span>
        </div>
      </div>
    ),
    { ...size }
  );
}
