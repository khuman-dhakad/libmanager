import fs from "node:fs";
import path from "node:path";
import matter from "gray-matter";

const GUIDES_DIR = path.join(process.cwd(), "src", "content", "guides");

export interface GuideFrontmatter {
  slug: string;
  title: string;
  description: string;
  category: string;
  language: "en" | "hi";
  publishedAt: string;
  updatedAt: string;
  keywords: string[];
}

export interface TocHeading {
  id: string;
  text: string;
  level: 2 | 3;
}

export interface GuideEntry {
  frontmatter: GuideFrontmatter;
  content: string;
  readingTimeMinutes: number;
  toc: TocHeading[];
}

export function slugifyHeading(raw: string): string {
  const cleaned = raw
    .trim()
    .toLowerCase()
    .replace(/[`*_~()[\]{}?!.,:;'"/\\]/g, "")
    .replace(/\s+/g, "-");
  return cleaned || "section";
}

function extractToc(markdownBody: string): TocHeading[] {
  const lines = markdownBody.split(/\r?\n/);
  const headings: TocHeading[] = [];
  const used = new Map<string, number>();
  let inFence = false;

  for (const line of lines) {
    const trimmed = line.trim();
    if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
      inFence = !inFence;
      continue;
    }
    if (inFence) continue;
    const match = /^(#{2,3})\s+(.+)$/.exec(trimmed);
    if (!match) continue;
    const level = match[1]!.length as 2 | 3;
    const rawText = match[2]!.trim().replace(/[*_`]/g, "");
    const baseId = slugifyHeading(rawText);
    const count = used.get(baseId) ?? 0;
    used.set(baseId, count + 1);
    const id = count === 0 ? baseId : `${baseId}-${count + 1}`;
    headings.push({ id, text: rawText, level });
  }
  return headings;
}

function estimateReadingMinutes(markdownBody: string): number {
  const plain = markdownBody
    .replace(/```[\s\S]*?```/g, " ")
    .replace(/<[^>]+>/g, " ")
    .replace(/[#*_>`-]/g, " ");
  const words = plain.trim().split(/\s+/).filter(Boolean).length;
  return Math.max(1, Math.ceil(words / 180));
}

export function getAllGuides(): GuideEntry[] {
  if (!fs.existsSync(GUIDES_DIR)) return [];
  const files = fs.readdirSync(GUIDES_DIR).filter((f) => f.endsWith(".mdx"));

  const guides = files.map((filename) => {
    const fullPath = path.join(GUIDES_DIR, filename);
    const raw = fs.readFileSync(fullPath, "utf8");
    const parsed = matter(raw);
    const slugFromFile = filename.replace(/\.mdx$/, "");
    const fm = parsed.data as Partial<GuideFrontmatter>;

    const frontmatter: GuideFrontmatter = {
      slug: fm.slug ?? slugFromFile,
      title: fm.title ?? slugFromFile,
      description: fm.description ?? "",
      category: fm.category ?? "Operations",
      language: fm.language === "hi" ? "hi" : "en",
      publishedAt: fm.publishedAt ?? "2026-11-01",
      updatedAt: fm.updatedAt ?? "2026-11-20",
      keywords: Array.isArray(fm.keywords) ? fm.keywords.map(String) : [],
    };

    return {
      frontmatter,
      content: parsed.content,
      readingTimeMinutes: estimateReadingMinutes(parsed.content),
      toc: extractToc(parsed.content),
    };
  });

  return guides.sort((a, b) =>
    b.frontmatter.publishedAt.localeCompare(a.frontmatter.publishedAt)
  );
}

export function getGuideBySlug(slug: string): GuideEntry | null {
  const all = getAllGuides();
  return all.find((g) => g.frontmatter.slug === slug) ?? null;
}
