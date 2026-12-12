import Link from "next/link";
import { BookOpen } from "lucide-react";
import { SITE_NAME, SUPPORT_EMAIL } from "@/lib/seo";

export function PublicFooter() {
  return (
    <footer className="border-t border-slate-200 bg-slate-900 text-slate-300">
      <div className="mx-auto max-w-7xl px-4 py-12 sm:px-6">
        <div className="grid grid-cols-1 gap-8 sm:grid-cols-2 lg:grid-cols-4">
          <div className="space-y-3">
            <Link href="/" className="inline-flex items-center gap-2 text-lg font-bold text-white">
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-blue-600 text-white">
                <BookOpen className="h-4 w-4" aria-hidden="true" />
              </span>
              <span>{SITE_NAME}</span>
            </Link>
            <p className="text-sm leading-relaxed text-slate-400">
              Built for Indian private self-study libraries and reading rooms. Zero shift clashes,
              AES-256 encrypted Aadhaar KYC, DPDP 2023 compliant, and ₹59/mo entry pricing.
            </p>
            <p className="text-xs text-slate-400">
              Support:{" "}
              <a href={`mailto:${SUPPORT_EMAIL}`} className="underline hover:text-white">
                {SUPPORT_EMAIL}
              </a>
            </p>
          </div>

          <div>
            <h3 className="text-xs font-semibold uppercase tracking-wider text-white">Product</h3>
            <ul className="mt-3 space-y-2 text-sm">
              <li>
                <Link href="/pricing" className="hover:text-white">
                  Seat-Bracket Pricing
                </Link>
              </li>
              <li>
                <Link href="/profit-calculator" className="hover:text-white">
                  Library Profit Calculator
                </Link>
              </li>
              <li>
                <Link href="/compare" className="hover:text-white">
                  Compare vs Excel &amp; Registers
                </Link>
              </li>
              <li>
                <Link href="/student" className="hover:text-white">
                  Student Portal PWA
                </Link>
              </li>
              <li>
                <Link href="/login" className="hover:text-white">
                  Start 30-Day Free Pro Trial
                </Link>
              </li>
            </ul>
          </div>

          <div>
            <h3 className="text-xs font-semibold uppercase tracking-wider text-white">
              Library Playbooks &amp; SEO Guides
            </h3>
            <ul className="mt-3 space-y-2 text-sm">
              <li>
                <Link href="/blog" className="hover:text-white">
                  All Guides (EN / हिन्दी)
                </Link>
              </li>
              <li>
                <Link href="/guides/how-to-start-private-study-library-india" className="hover:text-white">
                  How to Start a Study Library in India
                </Link>
              </li>
              <li>
                <Link href="/guides/shift-based-seat-management-guide" className="hover:text-white">
                  Shift-Based Seat Mapping Guide
                </Link>
              </li>
              <li>
                <Link
                  href="/guides/how-to-collect-pending-library-fees-whatsapp"
                  className="hover:text-white"
                >
                  Collect Pending Fees via WhatsApp
                </Link>
              </li>
              <li>
                <Link
                  href="/guides/library-ac-electricity-bill-calculation"
                  className="hover:text-white"
                >
                  लाइब्रेरी AC बिजली बिल कैलकुलेशन
                </Link>
              </li>
              <li>
                <Link
                  href="/guides/digital-qr-attendance-vs-paper-register"
                  className="hover:text-white"
                >
                  Digital QR Attendance vs Paper Register
                </Link>
              </li>
            </ul>
          </div>

          <div>
            <h3 className="text-xs font-semibold uppercase tracking-wider text-white">
              Legal &amp; DPDP Compliance
            </h3>
            <ul className="mt-3 space-y-2 text-sm">
              <li>
                <Link href="/privacy-policy" className="hover:text-white">
                  Privacy Policy (DPDP Act 2023)
                </Link>
              </li>
              <li>
                <Link href="/terms-of-service" className="hover:text-white">
                  Terms of Service
                </Link>
              </li>
              <li>
                <Link href="/dpa" className="hover:text-white">
                  Data Processing Agreement (DPA)
                </Link>
              </li>
              <li>
                <Link href="/cookie-policy" className="hover:text-white">
                  Cookie Policy
                </Link>
              </li>
              <li>
                <a href="/sitemap.xml" className="hover:text-white">
                  XML Sitemap
                </a>
              </li>
            </ul>
          </div>
        </div>

        <div className="mt-10 flex flex-wrap items-center justify-between gap-4 border-t border-slate-800 pt-6 text-xs text-slate-400">
          <p>© {new Date().getFullYear()} {SITE_NAME}. All rights reserved.</p>
          <p>Aligned with India DPDP Act 2023, GDPR &amp; Meta WhatsApp Business Utility Policies.</p>
        </div>
      </div>
    </footer>
  );
}
