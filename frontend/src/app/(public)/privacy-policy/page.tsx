import type { Metadata } from "next";
import Link from "next/link";
import {
  canonicalUrl,
  GRIEVANCE_EMAIL,
  ORGANIZATION_LEGAL_NAME,
  SITE_NAME,
  SUPPORT_EMAIL,
} from "@/lib/seo";
import { BreadcrumbJsonLd } from "@/components/seo/JsonLd";

export const metadata: Metadata = {
  title: "Privacy Policy — India DPDP Act 2023 & GDPR",
  description:
    "How LibManager protects study library owners and student data under India's Digital Personal Data Protection (DPDP) Act 2023: Data Fiduciary vs Processor roles, AES-256 KYC encryption, 90-day receipt auto-purging, and Grievance Officer details.",
  alternates: { canonical: canonicalUrl("/privacy-policy") },
};

export default function PrivacyPolicyPage() {
  return (
    <div className="bg-slate-50 py-12">
      <BreadcrumbJsonLd
        items={[
          { name: "Home", url: canonicalUrl("/") },
          { name: "Privacy Policy", url: canonicalUrl("/privacy-policy") },
        ]}
      />

      <article className="mx-auto max-w-4xl rounded-2xl border border-slate-200 bg-white px-6 py-10 sm:px-10 space-y-6 text-sm leading-7 text-slate-700">
        <header className="border-b border-slate-200 pb-6">
          <p className="text-xs font-semibold uppercase tracking-wider text-blue-600">
            DPDP Act 2023 &amp; GDPR Notice
          </p>
          <h1 className="mt-2 text-3xl font-extrabold text-slate-900">Privacy Policy</h1>
          <p className="mt-2 text-xs text-slate-500">
            Effective Date: November 25, 2026 · Entity: {ORGANIZATION_LEGAL_NAME}
          </p>
        </header>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">
            1. Statutory Roles Under India&apos;s DPDP Act, 2023
          </h2>
          <p>
            When a private self-study library or reading room uses <strong>{SITE_NAME}</strong> to
            register students, manage seat bookings, or collect fees:
          </p>
          <ul className="list-disc pl-6 space-y-1.5">
            <li>
              <strong>Data Fiduciary (Controller):</strong> The subscribing{" "}
              <strong>Library Owner / Study Hall Organization</strong> acts as the{" "}
              <em>Data Fiduciary</em> under Section 2(i) of India&apos;s Digital Personal Data
              Protection Act, 2023 (and Data Controller under GDPR). The Library Owner determines the
              purpose and lawful basis (notice + verifiable consent or legitimate Legitimate Uses)
              for collecting student profiles, parent contacts, and optional KYC documents.
            </li>
            <li>
              <strong>Data Processor:</strong> <strong>{ORGANIZATION_LEGAL_NAME}</strong> acts
              strictly as a <em>Data Processor</em> processing personal data solely on documented
              instructions from the Library Owner inside isolated tenant schemas protected by
              PostgreSQL Row-Level Security (RLS).
            </li>
          </ul>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">2. Personal Data We Process</h2>
          <ul className="list-disc pl-6 space-y-1.5">
            <li>
              <strong>Owner &amp; Staff Accounts:</strong> Full name, mobile number (OTP login),
              optional email, WhatsApp contact, branch address, and billing metadata.
            </li>
            <li>
              <strong>Student Member Records (Fixed &amp; Floating):</strong> Student full name,
              mobile &amp; WhatsApp phone, gender, seat/shift schedule, fee receipts, attendance
              timestamps, and configurable optional fields enabled in Branch Settings (
              <code>fatherName</code>, <code>dob</code>, <code>email</code>, <code>address</code>,{" "}
              <code>qualification</code>, <code>examGoal</code>, <code>emergencyContact</code>,{" "}
              <code>aadhaarNumber</code>, <code>photoUpload</code>, <code>aadhaarDocUpload</code>,{" "}
              <code>remarks</code>).
            </li>
          </ul>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">
            3. AES-256 Encryption of Aadhaar &amp; Sensitive KYC Documents
          </h2>
          <p>
            If a Library Owner enables Aadhaar capture, {SITE_NAME} applies strict cryptographic
            minimization:
          </p>
          <ul className="list-disc pl-6 space-y-1.5">
            <li>
              <strong>Envelope AES-256-GCM Encryption:</strong> Raw Aadhaar numbers are encrypted
              using authenticated AES-256-GCM prior to database persistence, accompanied by an
              HMAC-SHA256 blind index for duplicate validation without storing plaintext IDs in logs
              or backups. Staff tables only surface masked <code>aadhaarLast4</code> digits where
              authorized.
            </li>
            <li>
              <strong>Private Object Storage &amp; Signed URLs:</strong> Uploaded student photos and
              Aadhaar scan files live in non-public object buckets and can only be viewed through
              short-lived time-limited presigned URLs after RBAC verification.
            </li>
          </ul>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">
            4. 90-Day PDF Receipt Object Lifecycle &amp; Data Retention
          </h2>
          <p>
            Generated WhatsApp/Student Portal PDF fee receipts stored in object storage are subject
            to an automated <strong>90-day lifecycle purge</strong> policy after issuance (while
            structured accounting records remain available in the Library Owner&apos;s ledger for
            statutory tax audit compliance and can be re-rendered on demand while the subscription is
            active). Student KYC documents and closed tenant workspaces are permanently deleted
            following verified account cancellation and statutory notice periods.
          </p>
        </section>

        <section className="space-y-3">
          <h2 className="text-xl font-bold text-slate-900">5. Rights of Data Principals</h2>
          <p>
            Under the DPDP Act 2023 (and GDPR Chapter III), students and owners hold the right to:
            (a) request confirmation and summary of personal data processed, (b) seek correction or
            completion of inaccurate records, (c) withdraw consent and request erasure where
            retention is no longer mandated by Indian law, and (d) nominate an individual to
            exercise rights in case of incapacity. Students should contact their admitting Library
            Owner directly or escalate unresolved requests to our Grievance Officer below.
          </p>
        </section>

        <section className="rounded-xl border border-slate-200 bg-slate-50 p-5 space-y-2">
          <h2 className="text-lg font-bold text-slate-900">6. Grievance Officer Contact</h2>
          <p>
            In compliance with the DPDP Act 2023 and Information Technology Rules, you may contact our
            designated Data Protection &amp; Grievance Officer:
          </p>
          <p className="font-medium text-slate-900">
            Grievance Officer — {ORGANIZATION_LEGAL_NAME}
            <br />
            Grievance Email: <span className="text-blue-700">{GRIEVANCE_EMAIL}</span> · Support:{" "}
            <span className="text-blue-700">{SUPPORT_EMAIL}</span>
          </p>
          <p className="text-xs text-slate-500">
            We acknowledge privacy grievances within 48 hours and resolve requests within 15 working
            days. Also review our{" "}
            <Link href="/dpa" className="text-blue-600 underline">
              Data Processing Agreement (DPA)
            </Link>{" "}
            for minor protection rules and sub-processor disclosures.
          </p>
        </section>
      </article>
    </div>
  );
}
