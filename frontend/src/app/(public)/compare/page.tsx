import type { Metadata } from "next";
import Link from "next/link";
import { canonicalUrl } from "@/lib/seo";
import { BreadcrumbJsonLd } from "@/components/seo/JsonLd";

export const metadata: Metadata = {
  title: "Compare LibManager vs Registers, Excel & Legacy Tools",
  description:
    "Side-by-side comparison showing why Indian reading room owners switch from paper registers, Excel sheets, and per-seat billing tools to LibManager.",
  keywords: [
    "library software vs excel",
    "reading room register alternative",
    "best study library software india",
  ],
  alternates: { canonical: canonicalUrl("/compare") },
};

const ROWS = [
  {
    feature: "Pricing Scaling Model",
    libmanager: "Flat Seat-Brackets from ₹59/mo (unlimited shift admissions)",
    manual: "Zero software cost, high unbilled fee leakage",
    legacy: "Per-student / ₹15–₹25 per seat penalties",
  },
  {
    feature: "Shift Overlap & Double-Booking Prevention",
    libmanager: "1,440-minute bitmask + DB GiST exclusion constraint (even overnight)",
    manual: "Manual checking prone to double bookings",
    legacy: "Basic Fixed slots only; poor overnight handling",
  },
  {
    feature: "Floating (Seat-less Custom Hours) Support",
    libmanager: "First-class mode with custom start/end & separate dashboard metrics",
    manual: "Mixed awkwardly into paper margins",
    legacy: "Forced dummy seat creation or unsupported",
  },
  {
    feature: "WhatsApp Utility Automation & Cost Control",
    libmanager: "Included quota (200–1,800 msgs/mo) + free ₹0 Student PWA broadcasts",
    manual: "Manual individual texting by owner",
    legacy: "Expensive SMS packs or uncapped per-msg markups",
  },
  {
    feature: "QR Code Self-Registration & Attendance",
    libmanager: "Instant /join/slug branch QR onboarding + Student PWA desk check-in",
    manual: "Paper register proxy signing",
    legacy: "Biometric hardware lock-in (₹15,000+ upfront)",
  },
  {
    feature: "Aadhaar KYC & DPDP Act 2023 Security",
    libmanager: "AES-256-GCM encryption + blind HMAC index + private S3 signed URLs",
    manual: "Photocopies in unlocked folders",
    legacy: "Plaintext CSV storage or unencrypted uploads",
  },
  {
    feature: "Regional Indian Languages",
    libmanager: "9 Languages (EN, हिन्दी, मराठी, ગુજરાતી, বাংলা, ਪੰਜਾਬੀ, தமிழ், తెలుగు, ಕನ್ನಡ)",
    manual: "Handwritten local language",
    legacy: "English only",
  },
  {
    feature: "Multi-Branch & Granular Staff RBAC",
    libmanager: "Switch branches in 1 click; 17 granular staff permissions in Pro",
    manual: "Physical visits or phone calls required",
    legacy: "Separate accounts per branch",
  },
];

export default function ComparePage() {
  return (
    <div className="bg-slate-50 py-12">
      <BreadcrumbJsonLd
        items={[
          { name: "Home", url: canonicalUrl("/") },
          { name: "Compare", url: canonicalUrl("/compare") },
        ]}
      />

      <div className="mx-auto max-w-6xl px-4 sm:px-6 space-y-8">
        <div className="max-w-3xl">
          <h1 className="text-3xl font-bold tracking-tight text-slate-900 sm:text-4xl">
            LibManager vs Paper Registers, Excel &amp; Rigid Competitors
          </h1>
          <p className="mt-3 text-base text-slate-600">
            See why high-occupancy libraries across Mukherjee Nagar, Rajinder Nagar, Kota, Patna, and Pune migrate off spreadsheets in under 15 minutes via CSV bulk import.
          </p>
        </div>

        <div
          tabIndex={0}
          role="region"
          aria-labelledby="compare-caption"
          className="table-wrapper responsive-stack rounded-2xl border border-slate-200 bg-white shadow-xs"
        >
          <table className="w-full text-left text-sm">
            <caption id="compare-caption" className="visually-hidden">
              Feature comparison between LibManager, Paper Registers/Excel, and Per-Seat Competitors
            </caption>
            <thead className="border-b border-slate-200 bg-slate-900 text-xs uppercase text-slate-100">
              <tr>
                <th scope="col" className="px-5 py-4 font-semibold">Operational Capability</th>
                <th scope="col" className="px-5 py-4 font-semibold text-blue-300">LibManager SaaS</th>
                <th scope="col" className="px-5 py-4 font-semibold">Registers &amp; Excel</th>
                <th scope="col" className="px-5 py-4 font-semibold">Legacy Library Tools</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {ROWS.map((row) => (
                <tr key={row.feature} className="hover:bg-slate-50/70">
                  <th scope="row" className="px-5 py-4 font-semibold text-slate-900">
                    {row.feature}
                  </th>
                  <td
                    data-col-label="LibManager"
                    className="px-5 py-4 font-medium text-emerald-800 bg-emerald-50/40"
                  >
                    {row.libmanager}
                  </td>
                  <td data-col-label="Registers / Excel" className="px-5 py-4 text-slate-600">
                    {row.manual}
                  </td>
                  <td data-col-label="Legacy Tools" className="px-5 py-4 text-slate-600">
                    {row.legacy}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-4 rounded-2xl bg-blue-600 px-6 py-7 text-white sm:px-8">
          <div>
            <h2 className="text-xl font-bold">Migrate your existing Excel student sheet in 2 minutes</h2>
            <p className="mt-1 text-sm text-blue-100">
              Start your 30-day free Pro trial and upload students safely with zero credit card.
            </p>
          </div>
          <Link
            href="/login"
            className="inline-flex min-h-11 items-center rounded-xl bg-white px-5 py-2.5 text-sm font-bold text-blue-700 hover:bg-blue-50"
          >
            Start Free Pro Trial
          </Link>
        </div>
      </div>
    </div>
  );
}
