"use client";

import * as React from "react";
import Link from "next/link";
import { Clock, Search } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/form-controls";
import { formatDateShort } from "@/lib/utils";

export interface BlogCardSummary {
  slug: string;
  title: string;
  description: string;
  category: string;
  language: "en" | "hi";
  publishedAt: string;
  readingTimeMinutes: number;
}

export function BlogIndexClient({ guides }: { guides: BlogCardSummary[] }) {
  const [selectedCategory, setSelectedCategory] = React.useState("ALL");
  const [selectedLang, setSelectedLang] = React.useState<"ALL" | "en" | "hi">("ALL");
  const [query, setQuery] = React.useState("");

  const categories = React.useMemo(
    () => ["ALL", ...Array.from(new Set(guides.map((g) => g.category)))],
    [guides]
  );

  const filtered = React.useMemo(() => {
    const q = query.trim().toLowerCase();
    return guides.filter((g) => {
      if (selectedCategory !== "ALL" && g.category !== selectedCategory) return false;
      if (selectedLang !== "ALL" && g.language !== selectedLang) return false;
      if (q && !`${g.title} ${g.description} ${g.category}`.toLowerCase().includes(q)) return false;
      return true;
    });
  }, [guides, selectedCategory, selectedLang, query]);

  return (
    <div className="space-y-8">
      {/* Filter Controls */}
      <div className="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-4 sm:p-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap gap-2" role="group" aria-label="Filter by category">
            {categories.map((cat) => (
              <button
                key={cat}
                type="button"
                aria-pressed={selectedCategory === cat}
                onClick={() => setSelectedCategory(cat)}
                className={`min-h-10 rounded-lg px-3.5 py-1.5 text-xs font-semibold transition-colors cursor-pointer ${
                  selectedCategory === cat
                    ? "bg-blue-600 text-white"
                    : "bg-slate-100 text-slate-700 hover:bg-slate-200"
                }`}
              >
                {cat === "ALL" ? "All Categories" : cat}
              </button>
            ))}
          </div>

          <div className="flex items-center gap-1.5" role="group" aria-label="Filter by language">
            {(
              [
                { id: "ALL", label: "All Languages" },
                { id: "en", label: "English" },
                { id: "hi", label: "हिन्दी" },
              ] as const
            ).map((l) => (
              <button
                key={l.id}
                type="button"
                aria-pressed={selectedLang === l.id}
                onClick={() => setSelectedLang(l.id)}
                className={`min-h-10 rounded-lg border px-3 py-1.5 text-xs font-semibold cursor-pointer ${
                  selectedLang === l.id
                    ? "border-blue-600 bg-blue-50 text-blue-800"
                    : "border-slate-200 text-slate-600 hover:bg-slate-50"
                }`}
              >
                {l.label}
              </button>
            ))}
          </div>
        </div>

        <div className="relative max-w-md">
          <Search className="pointer-events-none absolute left-3 top-3.5 h-4 w-4 text-slate-400" aria-hidden="true" />
          <label htmlFor="blog-search" className="visually-hidden">
            Search guides
          </label>
          <Input
            id="blog-search"
            type="search"
            placeholder="Search library guides, WhatsApp scripts, AC cost..."
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            className="pl-9"
          />
        </div>
      </div>

      {/* Article Cards */}
      <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
        {filtered.map((guide) => (
          <Card key={guide.slug} className="flex flex-col justify-between hover:border-blue-400 transition-colors">
            <CardHeader>
              <div className="flex items-center justify-between gap-2">
                <Badge variant="info">{guide.category}</Badge>
                <Badge variant={guide.language === "hi" ? "warning" : "default"}>
                  {guide.language === "hi" ? "हिन्दी" : "English"}
                </Badge>
              </div>
              <CardTitle className="mt-3 text-lg leading-snug">
                <Link href={`/guides/${guide.slug}`} className="hover:text-blue-600">
                  {guide.title}
                </Link>
              </CardTitle>
            </CardHeader>
            <CardContent className="flex flex-1 flex-col justify-between gap-4">
              <p className="text-sm leading-relaxed text-slate-600">{guide.description}</p>
              <div className="flex items-center justify-between border-t border-slate-100 pt-3 text-xs text-slate-500">
                <span className="inline-flex items-center gap-1">
                  <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                  {guide.readingTimeMinutes} min read
                </span>
                <span>{formatDateShort(guide.publishedAt)}</span>
              </div>
            </CardContent>
          </Card>
        ))}
      </div>

      {filtered.length === 0 ? (
        <div className="py-10 text-center">
          <p className="text-sm text-slate-500">
            No guides match that filter. Reset filters to view all playbooks.
          </p>
          <button
            type="button"
            onClick={() => {
              setSelectedCategory("ALL");
              setSelectedLang("ALL");
              setQuery("");
            }}
            className="mt-3 rounded-lg border border-slate-300 bg-white px-3.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 cursor-pointer"
          >
            Reset filters
          </button>
        </div>
      ) : null}
    </div>
  );
}
