import type { Metadata } from "next";
import Link from "next/link";
import { canonicalUrl } from "@/lib/seo";
import { BreadcrumbJsonLd } from "@/components/seo/JsonLd";
import { ProfitCalculatorClient } from "@/components/public/ProfitCalculatorClient";

export const metadata: Metadata = {
  title: "Library Profit & ROI Calculator India",
  description:
    "Calculate monthly net profit, shift-stacking multiplier revenue, electricity costs, and payback period for your private self-study library in India.",
  keywords: [
    "library profit calculator india",
    "study hall roi calculator",
    "reading room electricity cost",
    "study library business profit",
  ],
  alternates: { canonical: canonicalUrl("/profit-calculator") },
};

export default function ProfitCalculatorPage() {
  return (
    <div className="bg-slate-50 py-12">
      <BreadcrumbJsonLd
        items={[
          { name: "Home", url: canonicalUrl("/") },
          { name: "Profit Calculator", url: canonicalUrl("/profit-calculator") },
        ]}
      />

      <div className="mx-auto max-w-6xl px-4 sm:px-6 space-y-10">
        <div className="max-w-3xl">
          <h1 className="text-3xl font-bold tracking-tight text-slate-900 sm:text-4xl">
            Private Self-Study Library Profit Calculator
          </h1>
          <p className="mt-3 text-base text-slate-600">
            Model seat count, shift stacking (Morning + Afternoon + Evening + Night), hall rent, and AC bills to see real unit economics before signing a lease.
          </p>
        </div>

        <ProfitCalculatorClient />

        <div className="rounded-2xl border border-slate-200 bg-white p-6 sm:p-8">
          <h2 className="text-xl font-bold text-slate-900">
            Why Shift-Stacking Drives 80%+ of Profit in Indian Study Halls
          </h2>
          <p className="mt-2 text-sm leading-relaxed text-slate-600">
            Fixed hall rent and AC load stay largely constant whether a desk serves 1 Full-Day student at ₹1,400 or 2 half-day students (Morning ₹750 + Evening ₹750 = ₹1,500) plus a Night Shift aspirant (₹600 = ₹2,100 total). Managing multi-shift overlapping reservations manually leads to double-bookings; our bitmask + PostgreSQL GiST exclusion engine guarantees clash-free seat allocation automatically.
          </p>
          <div className="mt-4 flex flex-wrap gap-3">
            <Link
              href="/guides/how-to-start-private-study-library-india"
              className="text-sm font-semibold text-blue-600 hover:underline"
            >
              Read: Complete Guide to Starting a Study Library in India <span aria-hidden="true">→</span>
            </Link>
            <Link
              href="/guides/library-ac-electricity-bill-calculation"
              className="text-sm font-semibold text-blue-600 hover:underline"
            >
              Read: लाइब्रेरी AC बिजली बिल कैलकुलेशन <span aria-hidden="true">→</span>
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
}
