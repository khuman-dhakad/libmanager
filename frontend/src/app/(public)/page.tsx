import type { Metadata } from "next";
import Link from "next/link";
import {
  Building2,
  CalendarClock,
  Globe,
  Grid2x2,
  MessageSquare,
  QrCode,
  ShieldCheck,
} from "lucide-react";
import { canonicalUrl } from "@/lib/seo";
import {
  BreadcrumbJsonLd,
  FaqJsonLd,
  SoftwareApplicationJsonLd,
} from "@/components/seo/JsonLd";
import { HeroSeatMapPreview } from "@/components/public/HeroSeatMapPreview";
import { SeatBracketPricingSection } from "@/components/public/SeatBracketPricingSection";
import { Badge } from "@/components/ui/badge";

export const metadata: Metadata = {
  title: "LibManager — Self-Study Library & Reading Room Management SaaS India",
  description:
    "Manage shift-based study hall seats, floating admissions, QR attendance, automated WhatsApp PDF receipts, and multi-branch profits starting at ₹59/mo.",
  keywords: [
    "self study library software india",
    "reading room management system",
    "library seat management software",
    "whatsapp library fee receipt",
    "study hall management app",
  ],
  alternates: { canonical: canonicalUrl("/") },
};

const LANDING_FEATURES = [
  {
    icon: Grid2x2,
    title: "Zero Shift-Clash Seat Map",
    body: "Stack Morning, Afternoon, Evening, and Overnight students onto the same desk safely using 1,440-minute interval clash detection and database constraints.",
  },
  {
    icon: CalendarClock,
    title: "Fixed & Floating Mode Built In",
    body: "Admit dedicated fixed-seat students or seat-less Floating study-pass members with custom hours — tracked independently in every revenue & daily report.",
  },
  {
    icon: QrCode,
    title: "QR Onboarding & Desk Check-In",
    body: "Students scan your branch QR to self-register into your Pending Approval queue, then use their PWA Student Portal to mark attendance and download receipts.",
  },
  {
    icon: MessageSquare,
    title: "WhatsApp Receipts & ₹0 PWA Notices",
    body: "Send branded PDF fee receipts & pre-expiry reminders on WhatsApp within quota caps, plus broadcast holiday or Wi-Fi notices free inside the Student PWA.",
  },
  {
    icon: Building2,
    title: "Multi-Branch & 17-Role Staff RBAC",
    body: "Switch branches in one click from the top bar and control what branch managers or desk operators can view, edit, collect, or export.",
  },
  {
    icon: Globe,
    title: "9 Indian Languages & DPDP Privacy",
    body: "Localized in English, हिन्दी, मराठी, ગુજરાતી, বাংলা, ਪੰਜਾਬੀ, தமிழ், తెలుగు, and ಕನ್ನಡ with AES-256-GCM encrypted Aadhaar storage under DPDP Act 2023.",
  },
];

const LANDING_FAQS = [
  {
    question: "Can one chair host both a Morning student and an Evening student cleanly?",
    answer:
      "Yes. LibManager treats every reservation as a minute-level time interval across dates, including overnight shifts that cross midnight. When you book a seat for Morning Shift, it stays open for Evening Shift on that same seat while automatically blocking Full-Day overbooking.",
  },
  {
    question: "Do students need to download an app from the Play Store?",
    answer:
      "No. Your Student Portal (/student) works as a zero-install mobile web PWA over SMS OTP. Students view their Digital ID Card, scan your daily desk QR token, read free branch announcements, and download PDF fee receipts directly.",
  },
  {
    question: "How much does it cost to run a 60-seat reading room?",
    answer:
      "A 51–100 seat library starts at ₹99/month (₹990/year) on Basic, ₹199/month on Mini (with 400 WhatsApp Utility receipts), or ₹399/month on Pro (with unlimited branches, staff RBAC, and 600 WhatsApp messages). Every account starts on a full 30-day free Pro trial with no card required.",
  },
  {
    question: "How is student Aadhaar & phone data protected?",
    answer:
      "All Aadhaar numbers are encrypted at rest with envelope AES-256-GCM before hitting PostgreSQL, KYC uploads live in private bucket storage accessed solely via short-lived presigned URLs, and multi-tenant isolation is enforced via PostgreSQL Row-Level Security.",
  },
];

export default function PublicLandingPage() {
  return (
    <div>
      <SoftwareApplicationJsonLd />
      <BreadcrumbJsonLd items={[{ name: "Home", url: canonicalUrl("/") }]} />
      <FaqJsonLd items={LANDING_FAQS} />

      {/* Hero Section */}
      <section className="relative overflow-hidden bg-gradient-to-b from-blue-50/70 via-white to-white pt-12 pb-16 sm:pt-16 sm:pb-24">
        <div className="mx-auto grid max-w-7xl grid-cols-1 items-center gap-12 px-4 sm:px-6 lg:grid-cols-12">
          <div className="space-y-6 lg:col-span-6">
            <Badge variant="info" className="gap-1.5 px-3 py-1 text-xs">
              <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
              Engineered for Indian Reading Rooms &amp; Study Libraries
            </Badge>

            <h1 className="text-4xl font-extrabold tracking-tight text-slate-900 sm:text-5xl">
              Run Your Self-Study Library Without{" "}
              <span className="text-blue-600">Shift Clashes</span> or{" "}
              <span className="text-emerald-600">Fee Leakage</span>
            </h1>

            <p className="text-lg leading-relaxed text-slate-600">
              Replace messy paper registers and Excel sheets with automated Fixed + Floating seat
              allocation, QR student onboarding, instant WhatsApp PDF receipts, and real-time profit
              reports across 9 Indian languages.
            </p>

            <div className="flex flex-wrap items-center gap-3 pt-1">
              <Link
                href="/login"
                className="inline-flex min-h-12 items-center justify-center rounded-xl bg-blue-600 px-6 py-3 text-sm font-bold text-white shadow-md hover:bg-blue-700"
              >
                Start 30-Day Free Pro Trial — No Credit Card Required
              </Link>
              <Link
                href="/profit-calculator"
                className="inline-flex min-h-12 items-center justify-center rounded-xl border border-slate-300 bg-white px-5 py-3 text-sm font-semibold text-slate-800 hover:bg-slate-50"
              >
                Calculate Hall Profit
              </Link>
            </div>

            {/* Trust / Architecture Proof Metrics */}
            <dl className="grid grid-cols-2 gap-4 border-t border-slate-200 pt-6 sm:grid-cols-4">
              <div>
                <dt className="text-xs text-slate-500">Entry Bracket</dt>
                <dd className="text-lg font-bold text-slate-900">₹59/mo</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-500">Multi-Tenant Scale</dt>
                <dd className="text-lg font-bold text-slate-900">500k+ Students</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-500">Regional UI</dt>
                <dd className="text-lg font-bold text-slate-900">9 Languages</dd>
              </div>
              <div>
                <dt className="text-xs text-slate-500">API Target</dt>
                <dd className="text-lg font-bold text-slate-900">&lt;100ms p95</dd>
              </div>
            </dl>
          </div>

          <div className="lg:col-span-6">
            <HeroSeatMapPreview />
          </div>
        </div>
      </section>

      {/* Feature Showcase Grid */}
      <section className="mx-auto max-w-7xl px-4 py-14 sm:px-6">
        <div className="mx-auto max-w-2xl text-center">
          <h2 className="text-3xl font-bold tracking-tight text-slate-900">
            Every Workflow an Indian Library Owner Actually Needs
          </h2>
          <p className="mt-3 text-base text-slate-600">
            Designed around half-day shifts, full-day aspirants, monthly renewals, buffer grace days, and strict desk accountability.
          </p>
        </div>

        <div className="mt-10 grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
          {LANDING_FEATURES.map((feat) => {
            const Icon = feat.icon;
            return (
              <div
                key={feat.title}
                className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs transition-shadow hover:shadow-md"
              >
                <div className="inline-flex h-11 w-11 items-center justify-center rounded-xl bg-blue-50 text-blue-600">
                  <Icon className="h-5 w-5" aria-hidden="true" />
                </div>
                <h3 className="mt-4 text-lg font-bold text-slate-900">{feat.title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-slate-600">{feat.body}</p>
              </div>
            );
          })}
        </div>
      </section>

      {/* Embedded Seat-Bracket Pricing */}
      <div className="border-y border-slate-200 bg-slate-50/70">
        <SeatBracketPricingSection />
      </div>

      {/* Playbooks Preview Strip */}
      <section className="mx-auto max-w-7xl px-4 py-14 sm:px-6">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <h2 className="text-2xl font-bold text-slate-900">
              Guides &amp; Growth Playbooks (English &amp; हिन्दी)
            </h2>
            <p className="mt-1 text-sm text-slate-600">
              Practical unit economics, AC electricity math, and WhatsApp fee recovery scripts.
            </p>
          </div>
          <Link href="/blog" className="text-sm font-semibold text-blue-600 hover:underline">
            Explore All 5 Playbooks <span aria-hidden="true">→</span>
          </Link>
        </div>

        <div className="mt-6 grid grid-cols-1 gap-4 md:grid-cols-3">
          <Link
            href="/guides/how-to-start-private-study-library-india"
            className="rounded-xl border border-slate-200 bg-white p-5 hover:border-blue-400"
          >
            <Badge variant="info">Setup &amp; ROI</Badge>
            <h3 className="mt-3 font-bold text-slate-900">
              How to Start a Private Study Library in India (2026 Blueprint)
            </h3>
            <p className="mt-1 text-xs text-slate-500">Fixtures, cabins, Wi-Fi, capex &amp; payback</p>
          </Link>
          <Link
            href="/guides/how-to-collect-pending-library-fees-whatsapp"
            className="rounded-xl border border-slate-200 bg-white p-5 hover:border-blue-400"
          >
            <Badge variant="success">English + हिन्दी</Badge>
            <h3 className="mt-3 font-bold text-slate-900">
              फीस न देने वाले स्टूडेंट्स से फीस कैसे लें (WhatsApp Recovery Guide)
            </h3>
            <p className="mt-1 text-xs text-slate-500">Polite scripts, buffer rules &amp; auto alerts</p>
          </Link>
          <Link
            href="/guides/library-ac-electricity-bill-calculation"
            className="rounded-xl border border-slate-200 bg-white p-5 hover:border-blue-400"
          >
            <Badge variant="warning">हिन्दी गाइड</Badge>
            <h3 className="mt-3 font-bold text-slate-900">
              लाइब्रेरी में AC का बिजली बिल कितना आता है: पूरा हिसाब
            </h3>
            <p className="mt-1 text-xs text-slate-500">Tonnage, inverter savings &amp; per-seat costing</p>
          </Link>
        </div>
      </section>

      {/* Searchable FAQ Accordion */}
      <section
        id="faq"
        aria-labelledby="home-faq-heading"
        className="mx-auto max-w-4xl scroll-mt-24 px-4 pb-16 sm:px-6"
      >
        <h2 id="home-faq-heading" className="text-2xl font-bold text-slate-900">
          Common Questions from Reading Room Owners
        </h2>
        <div className="faq-accordion mt-6 space-y-3">
          {LANDING_FAQS.map((item) => (
            <details key={item.question}>
              <summary>{item.question}</summary>
              <div className="border-t border-slate-100 px-5 py-4 text-sm leading-relaxed text-slate-600">
                {item.answer}
              </div>
            </details>
          ))}
        </div>
      </section>
    </div>
  );
}
