import type { Metadata } from "next";
import type { ReactNode } from "react";

export const metadata: Metadata = {
  title: "Student Portal PWA",
  description: "View your library digital ID card, mark QR attendance, and download fee receipts.",
  robots: {
    index: false,
    follow: false,
  },
};

export default function StudentPortalLayout({ children }: { children: ReactNode }) {
  return children;
}
