import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { compileMDX } from "next-mdx-remote/rsc";
import remarkGfm from "remark-gfm";
import { ArrowLeft, Clock, ListOrdered } from "lucide-react";
import { canonicalUrl } from "@/lib/seo";
import { getAllGuides, getGuideBySlug } from "@/lib/guides";
import { createMdxComponents, TrialCta } from "@/components/blog/MdxComponents";
import { ArticleJsonLd, BreadcrumbJsonLd } from "@/components/seo/JsonLd";
import { Badge } from "@/components/ui/badge";
import { formatDateShort } from "@/lib/utils";

export function generateStaticParams() {
  return getAllGuides().map((g) => ({ slug: g.frontmatter.slug }));
}

export async function generateMetadata({
  params,
}: {
  params: Promise<{ slug: string }>;
}): Promise<Metadata> {
  const { slug } = await params;
  const guide = getGuideBySlug(slug);
  if (!guide) {
    return { title: "Guide Not Found" };
  }
  const url = canonicalUrl(`/guides/${guide.frontmatter.slug}`);
  return {
    title: guide.frontmatter.title,
    description: guide.frontmatter.description,
    keywords: guide.frontmatter.keywords,
    alternates: { canonical: url },
    openGraph: {
      type: "article",
      url,
      title: guide.frontmatter.title,
      description: guide.frontmatter.description,
      publishedTime: guide.frontmatter.publishedAt,
      modifiedTime: guide.frontmatter.updatedAt,
      locale: guide.frontmatter.language === "hi" ? "hi_IN" : "en_IN",
    },
  };
}

export default async function GuideArticlePage({
  params,
}: {
  params: Promise<{ slug: string }>;
}) {
  const { slug } = await params;
  const guide = getGuideBySlug(slug);
  if (!guide) notFound();

  const { content } = await compileMDX({
    source: guide.content,
    options: {
      mdxOptions: {
        remarkPlugins: [remarkGfm],
      },
    },
    components: createMdxComponents(),
  });

  const articleUrl = canonicalUrl(`/guides/${guide.frontmatter.slug}`);

  return (
    <div className="bg-white py-10 sm:py-14">
      <ArticleJsonLd
        title={guide.frontmatter.title}
        description={guide.frontmatter.description}
        url={articleUrl}
        publishedAt={guide.frontmatter.publishedAt}
        updatedAt={guide.frontmatter.updatedAt}
        language={guide.frontmatter.language}
      />
      <BreadcrumbJsonLd
        items={[
          { name: "Home", url: canonicalUrl("/") },
          { name: "Blog & Guides", url: canonicalUrl("/blog") },
          { name: guide.frontmatter.title, url: articleUrl },
        ]}
      />

      <div className="mx-auto max-w-6xl px-4 sm:px-6">
        <Link
          href="/blog"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-blue-600 hover:underline"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to All Library Playbooks
        </Link>

        <header className="mt-5 max-w-4xl border-b border-slate-200 pb-6">
          <div className="flex flex-wrap items-center gap-2">
            <Badge variant="info">{guide.frontmatter.category}</Badge>
            <Badge variant={guide.frontmatter.language === "hi" ? "warning" : "default"}>
              {guide.frontmatter.language === "hi" ? "हिन्दी गाइड" : "English Guide"}
            </Badge>
            <span className="inline-flex items-center gap-1 text-xs text-slate-500">
              <Clock className="h-3.5 w-3.5" aria-hidden="true" />
              {guide.readingTimeMinutes} min read
            </span>
            <span className="text-xs text-slate-400">
              Updated {formatDateShort(guide.frontmatter.updatedAt)}
            </span>
          </div>

          <h1 className="mt-4 text-3xl font-extrabold tracking-tight text-slate-900 sm:text-4xl">
            {guide.frontmatter.title}
          </h1>
          <p className="mt-3 text-base leading-relaxed text-slate-600">
            {guide.frontmatter.description}
          </p>
        </header>

        <div className="mt-8 grid grid-cols-1 gap-10 lg:grid-cols-12">
          {/* Table of Contents */}
          <aside className="lg:col-span-4 lg:order-last">
            <div className="sticky top-24 space-y-5">
              {guide.toc.length > 0 ? (
                <nav
                  aria-label="Table of contents"
                  className="rounded-2xl border border-slate-200 bg-slate-50 p-5"
                >
                  <p className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-slate-700">
                    <ListOrdered className="h-4 w-4 text-blue-600" aria-hidden="true" />
                    Table of Contents
                  </p>
                  <ul className="mt-3 space-y-2 text-sm">
                    {guide.toc.map((heading) => (
                      <li
                        key={heading.id}
                        className={heading.level === 3 ? "pl-3 text-xs" : "font-medium"}
                      >
                        <a
                          href={`#${heading.id}`}
                          className="text-slate-600 hover:text-blue-600 hover:underline"
                        >
                          {heading.text}
                        </a>
                      </li>
                    ))}
                  </ul>
                </nav>
              ) : null}

              <div className="rounded-2xl bg-slate-900 p-5 text-white">
                <p className="text-sm font-bold">Ready to digitize your study hall?</p>
                <p className="mt-1.5 text-xs leading-relaxed text-slate-300">
                  Start with a full 30-day Pro trial (no card required). Keep plans from ₹59/mo afterwards.
                </p>
                <Link
                  href="/login"
                  className="mt-4 inline-flex min-h-10 w-full items-center justify-center rounded-lg bg-blue-600 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500"
                >
                  Start Free 30-Day Pro Trial
                </Link>
              </div>
            </div>
          </aside>

          {/* Rendered MDX Article */}
          <article lang={guide.frontmatter.language} className="min-w-0 lg:col-span-8">
            {content}
            <TrialCta />
          </article>
        </div>
      </div>
    </div>
  );
}
