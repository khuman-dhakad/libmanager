import type { Metadata } from "next";
import Link from "next/link";
import { canonicalUrl } from "@/lib/seo";
import {
  BreadcrumbJsonLd,
  FaqJsonLd,
  SoftwareApplicationJsonLd,
} from "@/components/seo/JsonLd";
import { SeatBracketPricingSection } from "@/components/public/SeatBracketPricingSection";

export const metadata: Metadata = {
  title: "Pricing — Seat-Bracket Plans from ₹59/mo",
  description:
    "Fair seat-bracket pricing for private study libraries in India. Basic ₹59–₹199/mo, Mini ₹159–₹349/mo, Pro ₹349–₹599/mo with 30-day free Pro trial.",
  keywords: [
    "library management software pricing india",
    "reading room saas plans",
    "seat bracket library pricing",
    "libmanager pricing",
  ],
  alternates: { canonical: canonicalUrl("/pricing") },
};

const PRICING_FAQS = [
  {
    question: "How does seat-bracket pricing count active seats vs students?",
    answer:
      "You pay based on physical reading seats across your active branches (1–50, 51–100, 101–200, or 201+ seats). If a 50-seat library admits 130 students across Morning, Evening, Night, and Floating shifts, you still stay in the lowest 1–50 seat bracket.",
  },
  {
    question: "What happens after the 30-day free Pro trial ends?",
    answer:
      "Your library starts with full Pro access (multi-branch, staff RBAC, PDF WhatsApp receipts, pre-expiry alerts) for 30 days with no credit card required. Before expiry you can pick Basic (from ₹59/mo), Mini, or Pro; if unpaid after trial, your data stays safe with 3+ buffer recovery days.",
  },
  {
    question: "Are WhatsApp Utility receipt messages charged extra?",
    answer:
      "No hidden markup inside your plan allowance. Mini includes 200–1,200 monthly WhatsApp Utility messages and Pro includes 300–1,800 messages per bracket, while unlimited in-app Student PWA announcements always cost ₹0.",
  },
  {
    question: "Does Yearly billing reduce cost?",
    answer:
      "Yes. Annual billing charges 10 months for 12 months of access — saving ~17% (2 months free) across every bracket.",
  },
];

export default function PricingPage() {
  return (
    <div>
      <SoftwareApplicationJsonLd />
      <BreadcrumbJsonLd
        items={[
          { name: "Home", url: canonicalUrl("/") },
          { name: "Pricing", url: canonicalUrl("/pricing") },
        ]}
      />
      <FaqJsonLd items={PRICING_FAQS} />

      <div className="bg-gradient-to-b from-slate-50 to-white pt-6">
        <SeatBracketPricingSection />
      </div>

      {/* Full Bracket Matrix Table */}
      <section className="mx-auto max-w-6xl px-4 py-12 sm:px-6">
        <h2 className="text-2xl font-bold text-slate-900">Complete Seat-Bracket Reference Table</h2>
        <p className="mt-1 text-sm text-slate-600">
          All prices exclude 18% GST. Annual billing gives 2 months free (10x monthly rate).
        </p>

        <div
          tabIndex={0}
          role="region"
          aria-labelledby="bracket-matrix-caption"
          className="table-wrapper responsive-stack mt-6 rounded-xl border border-slate-200 bg-white shadow-xs"
        >
          <table className="w-full text-left text-sm">
            <caption id="bracket-matrix-caption" className="visually-hidden">
              Seat-Bracket Monthly and Yearly Pricing Matrix in INR
            </caption>
            <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-600">
              <tr>
                <th scope="col" className="px-4 py-3.5 font-semibold">Seat Bracket</th>
                <th scope="col" className="px-4 py-3.5 font-semibold">Basic (Monthly / Yearly)</th>
                <th scope="col" className="px-4 py-3.5 font-semibold">Mini (Monthly / Yearly)</th>
                <th scope="col" className="px-4 py-3.5 font-semibold">Pro (Monthly / Yearly)</th>
                <th scope="col" className="px-4 py-3.5 font-semibold">Monthly WA Quota</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              <tr>
                <th scope="row" className="px-4 py-3.5 font-semibold text-slate-900">1 – 50 Seats</th>
                <td data-col-label="Basic" className="px-4 py-3.5">₹59/mo · ₹590/yr</td>
                <td data-col-label="Mini" className="px-4 py-3.5">₹159/mo · ₹1,590/yr</td>
                <td data-col-label="Pro" className="px-4 py-3.5 font-semibold text-blue-700">₹349/mo · ₹3,490/yr</td>
                <td data-col-label="WA Quota" className="px-4 py-3.5">0 / 200 / 300 msgs</td>
              </tr>
              <tr>
                <th scope="row" className="px-4 py-3.5 font-semibold text-slate-900">51 – 100 Seats</th>
                <td data-col-label="Basic" className="px-4 py-3.5">₹99/mo · ₹990/yr</td>
                <td data-col-label="Mini" className="px-4 py-3.5">₹199/mo · ₹1,990/yr</td>
                <td data-col-label="Pro" className="px-4 py-3.5 font-semibold text-blue-700">₹399/mo · ₹3,990/yr</td>
                <td data-col-label="WA Quota" className="px-4 py-3.5">0 / 400 / 600 msgs</td>
              </tr>
              <tr>
                <th scope="row" className="px-4 py-3.5 font-semibold text-slate-900">101 – 200 Seats</th>
                <td data-col-label="Basic" className="px-4 py-3.5">₹149/mo · ₹1,490/yr</td>
                <td data-col-label="Mini" className="px-4 py-3.5">₹269/mo · ₹2,690/yr</td>
                <td data-col-label="Pro" className="px-4 py-3.5 font-semibold text-blue-700">₹499/mo · ₹4,990/yr</td>
                <td data-col-label="WA Quota" className="px-4 py-3.5">0 / 800 / 1,200 msgs</td>
              </tr>
              <tr>
                <th scope="row" className="px-4 py-3.5 font-semibold text-slate-900">201+ Seats</th>
                <td data-col-label="Basic" className="px-4 py-3.5">₹199/mo · ₹1,990/yr</td>
                <td data-col-label="Mini" className="px-4 py-3.5">₹349/mo · ₹3,490/yr</td>
                <td data-col-label="Pro" className="px-4 py-3.5 font-semibold text-blue-700">₹599/mo · ₹5,990/yr</td>
                <td data-col-label="WA Quota" className="px-4 py-3.5">0 / 1,200 / 1,800 msgs</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      {/* Searchable FAQ Accordion */}
      <section
        id="faq"
        aria-labelledby="pricing-faq-heading"
        className="mx-auto max-w-4xl scroll-mt-24 px-4 pb-16 sm:px-6"
      >
        <h2 id="pricing-faq-heading" className="text-2xl font-bold text-slate-900">
          Pricing &amp; Billing FAQ
        </h2>
        <div className="faq-accordion mt-6 space-y-3">
          {PRICING_FAQS.map((item) => (
            <details key={item.question}>
              <summary>{item.question}</summary>
              <div className="border-t border-slate-100 px-5 py-4 text-sm leading-relaxed text-slate-600">
                {item.answer}
              </div>
            </details>
          ))}
        </div>

        <div className="mt-10 rounded-2xl bg-blue-50 p-6 text-center sm:p-8">
          <h3 className="text-lg font-bold text-slate-900">
            Want to model your hall&apos;s exact monthly profit first?
          </h3>
          <div className="mt-4 flex flex-wrap justify-center gap-3">
            <Link
              href="/profit-calculator"
              className="inline-flex min-h-11 items-center rounded-xl border border-blue-200 bg-white px-5 py-2.5 text-sm font-semibold text-blue-700 hover:bg-blue-50"
            >
              Open Profit Calculator
            </Link>
            <Link
              href="/login"
              className="inline-flex min-h-11 items-center rounded-xl bg-blue-600 px-5 py-2.5 text-sm font-semibold text-white hover:bg-blue-700"
            >
              Start 30-Day Free Pro Trial
            </Link>
          </div>
        </div>
      </section>
    </div>
  );
}
