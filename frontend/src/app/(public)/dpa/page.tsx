import type { Metadata } from "next";
import {
  canonicalUrl,
  GRIEVANCE_EMAIL,
  ORGANIZATION_LEGAL_NAME,
  SITE_NAME,
} from "@/lib/seo";
import { BreadcrumbJsonLd } from "@/components/seo/JsonLd";

export const metadata: Metadata = {
  title: "Data Processing Agreement (DPA) — DPDP 2023 & Minor Protection",
  description:
    "Binding Data Processing Agreement (DPA) for Indian study libraries: sub-processors (Cloud, Cloudflare R2, Meta WhatsApp), breach SLAs, and Minor Data Protection Clause.",
  alternates: { canonical: canonicalUrl("/dpa") },
};

const SUBPROCESSORS = [
  {
    name: "Cloud Compute & Managed PostgreSQL Provider (India Region)",
    purpose: "Multi-tenant relational storage with PostgreSQL Row-Level Security (RLS) & Redis cache",
    location: "Mumbai / Hyderabad (India)",
  },
  {
    name: "Cloudflare R2 / S3-Compatible Object Storage",
    purpose: "Encrypted branch logos, signatures, student KYC scans & 90-day PDF fee receipts",
    location: "APAC / India",
  },
  {
    name: "Meta Platforms (WhatsApp Cloud API)",
    purpose: "Delivery of transactional Utility templates (PDF receipts, fee dues, expiry reminders)",
    location: "Global Edge / US",
  },
  {
    name: "MSG91 (DLT-Registered SMS Gateway)",
    purpose: "Delivery of 6-digit authentication OTPs for library staff and Student Portal logins",
    location: "India",
  },
  {
    name: "Razorpay Software Pvt. Ltd.",
    purpose: "SaaS subscription checkout, GST billing invoices & payment webhook verification",
    location: "India",
  },
];

export default function DpaPage() {
  return (
    <div className="bg-slate-50 py-12">
      <BreadcrumbJsonLd
        items={[
          { name: "Home", url: canonicalUrl("/") },
          { name: "Data Processing Agreement (DPA)", url: canonicalUrl("/dpa") },
        ]}
      />

      <article className="mx-auto max-w-4xl rounded-2xl border border-slate-200 bg-white px-6 py-10 sm:px-10 space-y-6 text-sm leading-7 text-slate-700">
        <header className="border-b border-slate-200 pb-6">
          <p className="text-xs font-semibold uppercase tracking-wider text-blue-600">
            Standard Contractual Addendum
          </p>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">
            Data Processing Agreement (DPA)
          </h1>
          <p className="mt-2 text-xs text-slate-500">
            Between Customer (Data Fiduciary) and {ORGANIZATION_LEGAL_NAME} (Data Processor)
          </p>
        </header>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">1. Processor Security Obligations</h2>
          <p>
            {ORGANIZATION_LEGAL_NAME} processes student and branch personal data solely to deliver
            the {SITE_NAME} SaaS platform and enforces technical and organizational safeguards
            including TLS 1.3 transport security, envelope AES-256-GCM encryption for Aadhaar
            numbers, bcrypt/HMAC token hashing, short-lived presigned storage URLs, and tenant-scoped
            audit logs.
          </p>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">2. Authorized Sub-Processors</h2>
          <p>
            The Data Fiduciary authorizes the following vetted sub-processors necessary to operate
            SMS OTPs, PDF receipt delivery, billing, and cloud infrastructure:
          </p>

          <div
            tabIndex={0}
            role="region"
            aria-labelledby="subprocessors-caption"
            className="table-wrapper responsive-stack rounded-xl border border-slate-200"
          >
            <table className="w-full text-left text-xs sm:text-sm">
              <caption id="subprocessors-caption" className="visually-hidden">
                Authorized infrastructure and messaging sub-processors
              </caption>
              <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-600">
                <tr>
                  <th scope="col" className="px-4 py-3 font-semibold">Sub-Processor</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Processing Activity</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Region</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {SUBPROCESSORS.map((sp) => (
                  <tr key={sp.name}>
                    <th scope="row" className="px-4 py-3 font-semibold text-slate-900">
                      {sp.name}
                    </th>
                    <td data-col-label="Activity" className="px-4 py-3 text-slate-600">
                      {sp.purpose}
                    </td>
                    <td data-col-label="Region" className="px-4 py-3 text-slate-600 whitespace-nowrap">
                      {sp.location}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>

        <section className="rounded-xl border border-amber-200 bg-amber-50/70 p-5 space-y-2.5">
          <h2 className="text-lg font-bold text-slate-900">
            3. Mandatory Minor Data Protection Clause (DPDP Act Section 9)
          </h2>
          <p>
            Many Indian self-study libraries admit high-school, CUET, NEET, and JEE aspirants under
            the age of <strong>18 years</strong>. Pursuant to{" "}
            <strong>Section 9 of India&apos;s DPDP Act, 2023</strong>:
          </p>
          <ul className="list-disc pl-5 space-y-1.5 text-slate-800">
            <li>
              <strong>Verifiable Parental / Guardian Consent:</strong> The Library Owner (Data
              Fiduciary) bears sole legal responsibility to obtain and retain{" "}
              <strong>verifiable consent of the parent or lawful guardian</strong> prior to
              admitting any minor or capturing their phone number, photograph, emergency contact, or
              Aadhaar KYC details.
            </li>
            <li>
              <strong>Zero Profiling or Behavioral Tracking:</strong> {SITE_NAME} strictly
              prohibits tracking, behavioral monitoring, or targeted advertising directed at any
              student record, ensuring processing remains confined to study-seat administration and
              safety attendance.
            </li>
          </ul>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">
            4. Security Incident &amp; Breach Notification Timeline
          </h2>
          <p>
            Upon confirming a personal data breach affecting Customer tenant data,{" "}
            {ORGANIZATION_LEGAL_NAME} shall notify the Library Owner without undue delay and no
            later than <strong>72 hours</strong> via registered owner phone/email, providing
            affected scope, containment actions, and assistance required for regulatory reporting
            to the Data Protection Board of India or CERT-In. Contact{" "}
            <a href={`mailto:${GRIEVANCE_EMAIL}`} className="font-medium text-blue-700 underline">
              {GRIEVANCE_EMAIL}
            </a>{" "}
            for executed PDF counter-signatures.
          </p>
        </section>
      </article>
    </div>
  );
}
