import type { Metadata } from "next";
import type { ReactNode } from "react";

export const metadata: Metadata = {
  title: "Student Self-Registration",
  description: "Submit your study library admission request via branch QR registration.",
  robots: {
    index: false,
    follow: false,
  },
};

export default function PublicJoinLayout({ children }: { children: ReactNode }) {
  return children;
}
