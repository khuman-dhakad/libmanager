import * as React from "react";
import Link from "next/link";
import { slugifyHeading } from "@/lib/guides";

function plainText(children: React.ReactNode): string {
  if (typeof children === "string" || typeof children === "number") {
    return String(children);
  }
  if (Array.isArray(children)) {
    return children.map(plainText).join("");
  }
  if (React.isValidElement<{ children?: React.ReactNode }>(children)) {
    return plainText(children.props.children);
  }
  return "";
}

export function TrialCta({
  headline = "Automate Your Study Hall in 5 Minutes",
  body = "Start your 30-day free Pro trial with shift-clash protection, QR student onboarding, and WhatsApp fee receipts — starting at ₹59/mo afterwards.",
}: {
  headline?: string;
  body?: string;
}) {
  return (
    <aside className="my-8 rounded-2xl border border-blue-200 bg-gradient-to-r from-blue-50 to-indigo-50 p-6">
      <p className="text-base font-bold text-slate-900">{headline}</p>
      <p className="mt-1.5 text-sm text-slate-700">{body}</p>
      <div className="mt-4 flex flex-wrap gap-3">
        <Link
          href="/login"
          className="inline-flex min-h-10 items-center rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white no-underline hover:bg-blue-700"
        >
          Start 30-Day Free Pro Trial
        </Link>
        <Link
          href="/profit-calculator"
          className="inline-flex min-h-10 items-center rounded-lg border border-blue-300 bg-white px-4 py-2 text-sm font-semibold text-blue-700 no-underline hover:bg-blue-50"
        >
          Open Profit Calculator
        </Link>
      </div>
    </aside>
  );
}

export function WhatsappTemplate({
  title,
  message,
}: {
  title: string;
  message: string;
}) {
  return (
    <div className="my-5 rounded-xl border border-emerald-200 bg-emerald-50/70 p-4">
      <p className="text-xs font-bold uppercase tracking-wider text-emerald-800">{title}</p>
      <pre className="mt-2 whitespace-pre-wrap font-sans text-sm leading-relaxed text-slate-800">
        {message}
      </pre>
    </div>
  );
}

export function createMdxComponents() {
  const seenIds = new Map<string, number>();

  const nextHeadingId = (children: React.ReactNode) => {
    const base = slugifyHeading(plainText(children));
    const count = seenIds.get(base) ?? 0;
    seenIds.set(base, count + 1);
    return count === 0 ? base : `${base}-${count + 1}`;
  };

  return {
    TrialCta,
    WhatsappTemplate,
    h2: ({ children, ...props }: React.HTMLAttributes<HTMLHeadingElement>) => {
      const id = nextHeadingId(children);
      return (
        <h2
          id={id}
          {...props}
          className="mt-9 mb-3 scroll-mt-24 text-2xl font-bold tracking-tight text-slate-900"
        >
          {children}
        </h2>
      );
    },
    h3: ({ children, ...props }: React.HTMLAttributes<HTMLHeadingElement>) => {
      const id = nextHeadingId(children);
      return (
        <h3
          id={id}
          {...props}
          className="mt-6 mb-2 scroll-mt-24 text-lg font-bold text-slate-900"
        >
          {children}
        </h3>
      );
    },
    p: (props: React.HTMLAttributes<HTMLParagraphElement>) => (
      <p {...props} className="my-4 text-base leading-7 text-slate-700" />
    ),
    a: (props: React.AnchorHTMLAttributes<HTMLAnchorElement>) => (
      <a {...props} className="font-medium text-blue-600 underline hover:text-blue-700" />
    ),
    ul: (props: React.HTMLAttributes<HTMLUListElement>) => (
      <ul {...props} className="my-4 list-disc space-y-2 pl-6 text-slate-700" />
    ),
    ol: (props: React.HTMLAttributes<HTMLOListElement>) => (
      <ol {...props} className="my-4 list-decimal space-y-2 pl-6 text-slate-700" />
    ),
    li: (props: React.HTMLAttributes<HTMLLIElement>) => (
      <li {...props} className="leading-relaxed" />
    ),
    blockquote: (props: React.HTMLAttributes<HTMLQuoteElement>) => (
      <blockquote
        {...props}
        className="my-5 border-l-4 border-blue-500 bg-slate-50 px-4 py-3 text-sm italic text-slate-700"
      />
    ),
    table: (props: React.TableHTMLAttributes<HTMLTableElement>) => (
      <div className="table-wrapper my-6 rounded-xl border border-slate-200 bg-white" tabIndex={0} role="region" aria-label="Guide reference table">
        <table {...props} className="w-full text-left text-sm" />
      </div>
    ),
    thead: (props: React.HTMLAttributes<HTMLTableSectionElement>) => (
      <thead {...props} className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-600" />
    ),
    th: (props: React.ThHTMLAttributes<HTMLTableCellElement>) => (
      <th {...props} className="px-4 py-3 font-semibold text-slate-900" />
    ),
    td: (props: React.TdHTMLAttributes<HTMLTableCellElement>) => (
      <td {...props} className="border-t border-slate-100 px-4 py-3 text-slate-700" />
    ),
  };
}
