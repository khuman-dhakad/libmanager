import type { Metadata } from "next";
import Link from "next/link";
import { canonicalUrl, ORGANIZATION_LEGAL_NAME, SITE_NAME } from "@/lib/seo";
import { BreadcrumbJsonLd } from "@/components/seo/JsonLd";

export const metadata: Metadata = {
  title: "Cookie Policy — Strictly Necessary Auth & Preferences",
  description:
    "How LibManager uses HttpOnly authentication cookies and essential browser storage with zero third-party ad tracking.",
  alternates: { canonical: canonicalUrl("/cookie-policy") },
};

export default function CookiePolicyPage() {
  return (
    <div className="bg-slate-50 py-12">
      <BreadcrumbJsonLd
        items={[
          { name: "Home", url: canonicalUrl("/") },
          { name: "Cookie Policy", url: canonicalUrl("/cookie-policy") },
        ]}
      />

      <article className="mx-auto max-w-4xl rounded-2xl border border-slate-200 bg-white px-6 py-10 sm:px-10 space-y-6 text-sm leading-7 text-slate-700">
        <header className="border-b border-slate-200 pb-6">
          <p className="text-xs font-semibold uppercase tracking-wider text-blue-600">
            Browser Storage Transparency
          </p>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Cookie Policy</h1>
          <p className="mt-2 text-xs text-slate-500">
            Effective Date: November 25, 2026 · Entity: {ORGANIZATION_LEGAL_NAME}
          </p>
        </header>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">1. Strictly Necessary Session Cookies</h2>
          <p>
            {SITE_NAME} relies exclusively on minimal, security-hardened cookies and local storage
            tokens required to authenticate library owners, branch staff, and student portal
            members safely:
          </p>
          <ul className="list-disc pl-6 space-y-1.5">
            <li>
              <strong>
                Rotating Refresh Cookie (<code>HttpOnly</code>, <code>Secure</code>,{" "}
                <code>SameSite=Lax</code>):
              </strong>{" "}
              Preserves authenticated owner/staff sessions safely across page reloads while
              mitigating XSS token theft and CSRF attacks.
            </li>
            <li>
              <strong>
                Branch Context &amp; UI Language Preferences (<code>localStorage</code>):
              </strong>{" "}
              Stores your active <code>libmanager_active_branch_id</code> and preferred UI language
              code across our 9 supported Indian languages (<code>en</code>, <code>hi</code>,{" "}
              <code>mr</code>, <code>gu</code>, <code>bn</code>, <code>pa</code>, <code>ta</code>,{" "}
              <code>te</code>, <code>kn</code>).
            </li>
          </ul>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">
            2. Zero Third-Party Advertising or Cross-Site Trackers
          </h2>
          <p>
            {SITE_NAME} does <strong>not</strong> embed third-party ad-network retargeting pixels,
            social tracking beacons, or behavioral profiling scripts inside the library dashboard, QR
            self-registration forms (<code>/join/[slug]</code>), or Student PWA (<code>/student</code>).
          </p>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">3. Managing Cookies &amp; Storage</h2>
          <p>
            You may clear session storage and cookies anytime using your browser privacy controls or
            by clicking <strong>Logout</strong> inside the dashboard sidebar, which immediately
            revokes your refresh token in Redis on the server. For further details see our{" "}
            <Link href="/privacy-policy" className="text-blue-600 underline">
              Privacy Policy
            </Link>{" "}
            and{" "}
            <Link href="/terms-of-service" className="text-blue-600 underline">
              Terms of Service
            </Link>
            .
          </p>
        </section>
      </article>
    </div>
  );
}
