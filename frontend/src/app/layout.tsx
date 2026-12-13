import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import { AppProviders } from "@/components/providers/AppProviders";
import { SITE_URL, SITE_NAME } from "@/lib/seo";
import "./globals.css";

export const viewport: Viewport = {
  themeColor: "#2563eb",
};

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  title: {
    default: `${SITE_NAME} — Self-Study Library & Reading Room Management SaaS India`,
    template: `%s | ${SITE_NAME}`,
  },
  description:
    "All-in-one cloud SaaS for private self-study libraries and reading rooms in India. Shift-wise clash-free seat maps, floating admissions, QR attendance, automated WhatsApp PDF receipts, and multi-branch profit analytics starting at ₹59/mo.",
  manifest: "/manifest.webmanifest",
  appleWebApp: {
    capable: true,
    title: SITE_NAME,
    statusBarStyle: "default",
  },
  openGraph: {
    type: "website",
    locale: "en_IN",
    url: SITE_URL,
    siteName: SITE_NAME,
    title: `${SITE_NAME} — Private Self-Study Library Management Software`,
    description:
      "Stop losing ₹15,000/month to fee leakage and shift clashes. Launch your digital reading room in 5 minutes with a 30-day free Pro trial.",
  },
  twitter: {
    card: "summary_large_image",
    title: `${SITE_NAME} — Self-Study Library SaaS India`,
    description:
      "Shift-based seat booking, QR self-registration, WhatsApp PDF receipts & Student PWA starting ₹59/month.",
  },
};

export default function RootLayout({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <html lang="en">
      <body className="min-h-screen bg-slate-50 text-slate-900 antialiased">
        <AppProviders>{children}</AppProviders>
      </body>
    </html>
  );
}
