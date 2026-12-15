import type { Metadata } from "next";
import Link from "next/link";
import {
  canonicalUrl,
  ORGANIZATION_LEGAL_NAME,
  SITE_NAME,
  SUPPORT_EMAIL,
} from "@/lib/seo";
import { BreadcrumbJsonLd } from "@/components/seo/JsonLd";

export const metadata: Metadata = {
  title: "Terms of Service — Subscription, Seat Brackets & WhatsApp Utility Rules",
  description:
    "LibManager Terms of Service covering SaaS trial & billing, dynamic seat-bracket scaling, Meta WhatsApp Utility template fair-usage compliance, and SLA terms.",
  alternates: { canonical: canonicalUrl("/terms-of-service") },
};

export default function TermsOfServicePage() {
  return (
    <div className="bg-slate-50 py-12">
      <BreadcrumbJsonLd
        items={[
          { name: "Home", url: canonicalUrl("/") },
          { name: "Terms of Service", url: canonicalUrl("/terms-of-service") },
        ]}
      />

      <article className="mx-auto max-w-4xl rounded-2xl border border-slate-200 bg-white px-6 py-10 sm:px-10 space-y-6 text-sm leading-7 text-slate-700">
        <header className="border-b border-slate-200 pb-6">
          <p className="text-xs font-semibold uppercase tracking-wider text-blue-600">
            SaaS Master Subscription Agreement
          </p>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Terms of Service</h1>
          <p className="mt-2 text-xs text-slate-500">
            Effective Date: November 25, 2026 · Entity: {ORGANIZATION_LEGAL_NAME}
          </p>
        </header>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">1. Account &amp; 30-Day Free Pro Trial</h2>
          <p>
            Every newly onboarded library organization receives a <strong>30-day complimentary Pro
            trial</strong> automatically upon SMS OTP verification. Following trial expiration, you
            may select any active paid plan (Basic, Mini, or Pro). Organizations that do not renew
            revert to read-only recovery safeguards without arbitrary deletion of historical fee
            ledgers.
          </p>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">
            2. Seat-Bracket Adjustments &amp; Billing
          </h2>
          <p>
            {SITE_NAME} bills according to the total count of active physical seats configured across
            your branches (<code>1–50</code>, <code>51–100</code>, <code>101–200</code>, or{" "}
            <code>201+</code> seats), billed monthly or yearly (<code>10×</code> monthly fee per
            year) plus applicable <strong>18% Indian GST</strong> via authorized gateways
            (Razorpay). When you bulk-generate seats that move your organization into a higher seat
            bracket, subsequent renewals and upgrades automatically apply the corresponding bracket
            rate and monthly WhatsApp Utility allowance.
          </p>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">
            3. Meta WhatsApp Utility Template Fair-Usage Policy
          </h2>
          <p>
            Our Mini and Pro tiers provide transactional Meta WhatsApp Cloud API quotas strictly
            for verified <strong>Utility notifications</strong> (<code>UTILITY_RECEIPT</code>,{" "}
            <code>UTILITY_DUE</code>, and <code>UTILITY_EXPIRY</code>). Subscribers agree to:
          </p>
          <ul className="list-disc pl-6 space-y-1.5">
            <li>
              <strong>Zero Promotional Spam:</strong> Subscribers must NOT abuse Utility
              templates, student phone lists, or fee reminder triggers to transmit promotional offers,
              coaching advertisements, political solicitations, or third-party spam.
            </li>
            <li>
              <strong>Fair-Usage Caps:</strong> Automated enforcement restricts dispatches per
              organization quota (e.g., 200–1,800 messages/month depending on plan and bracket) and
              per-student monthly frequency caps (<code>2/student/mo</code> on Mini,{" "}
              <code>3/student/mo</code> on Pro) to protect Meta WABA quality ratings.
            </li>
            <li>
              <strong>Right to Throttle/Suspend:</strong> {ORGANIZATION_LEGAL_NAME} reserves the
              immediate right to pause outbound WhatsApp access if student block/spam reports spike
              or Meta template compliance policies are violated.
            </li>
          </ul>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">
            4. Library Owner Responsibilities (Minor &amp; KYC Compliance)
          </h2>
          <p>
            By turning on student Aadhaar number, photo, or document capture inside{" "}
            <strong>Profile → Student Form</strong>, you warrant that you display clear admission
            notices, enforce your own hall terms &amp; conditions, and obtain verifiable parental or
            legal guardian consent for any aspirant under 18 years of age as required by our{" "}
            <Link href="/dpa" className="text-blue-600 underline">
              Data Processing Agreement (DPA)
            </Link>
            .
          </p>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">
            5. Service Availability, Limitation of Liability &amp; Governing Law
          </h2>
          <p>
            We target <strong>99.9% monthly platform availability</strong> excluding scheduled
            low-traffic maintenance windows in IST nighttime hours. To the maximum extent permitted
            under Indian law, aggregate liability under this Agreement shall not exceed total
            subscription fees paid by the Customer in the preceding three (3) billing months. These
            Terms are governed by the laws of India with exclusive jurisdiction in the courts of New
            Delhi.
          </p>
          <p className="text-xs text-slate-500">
            Questions? Contact{" "}
            <a href={`mailto:${SUPPORT_EMAIL}`} className="font-medium text-blue-700 underline">
              {SUPPORT_EMAIL}
            </a>
            .
          </p>
        </section>
      </article>
    </div>
  );
}
