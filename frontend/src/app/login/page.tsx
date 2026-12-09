"use client";

import * as React from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { OtpLoginForm } from "@/components/auth/OtpLoginForm";
import { apiFetch, getStoredAccessToken, storeAuthSession } from "@/lib/api";
import type { AuthSession } from "@/lib/types";

export default function OwnerLoginPage() {
  const router = useRouter();

  React.useEffect(() => {
    if (getStoredAccessToken()) {
      router.replace("/dashboard");
    }
  }, [router]);

  return (
    <main className="flex min-h-screen flex-col items-center justify-center bg-slate-100 px-4 py-10">
      <div className="mb-6 text-center">
        <span className="inline-flex items-center rounded-full bg-blue-100 px-3 py-1 text-xs font-semibold text-blue-800">
          30-Day No-Card Pro Trial Included
        </span>
      </div>

      <OtpLoginForm
        title="Library Owner & Staff Sign In"
        subtitle="Sign in with mobile OTP or register your library in 30 seconds."
        showSignupFields
        onSendOtp={async (phone) => {
          await apiFetch("/api/v1/auth/send-otp", {
            method: "POST",
            skipAuthRefresh: true,
            body: JSON.stringify({ phone }),
          });
        }}
        onVerifyOtp={async ({ phone, otp, ownerName, libraryName }) => {
          const session = await apiFetch<AuthSession>("/api/v1/auth/verify-otp", {
            method: "POST",
            skipAuthRefresh: true,
            body: JSON.stringify({ phone, otp, ownerName, libraryName }),
          });
          storeAuthSession(session);
          router.replace("/dashboard");
        }}
      />

      <p className="mt-6 text-xs text-slate-600">
        Are you a library student?{" "}
        <Link href="/student" className="font-semibold text-blue-600 hover:underline">
          Open Student PWA Portal
        </Link>
      </p>
    </main>
  );
}
