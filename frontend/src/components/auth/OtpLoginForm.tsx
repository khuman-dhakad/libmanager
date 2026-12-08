"use client";

import * as React from "react";
import { Button } from "@/components/ui/button";
import { Input, Label } from "@/components/ui/form-controls";
import { ApiError } from "@/lib/api";

interface OtpLoginFormProps {
  title: string;
  subtitle: string;
  showSignupFields?: boolean;
  onSendOtp: (phone: string) => Promise<void>;
  onVerifyOtp: (params: {
    phone: string;
    otp: string;
    ownerName?: string;
    libraryName?: string;
  }) => Promise<void>;
}

export function OtpLoginForm({
  title,
  subtitle,
  showSignupFields = false,
  onSendOtp,
  onVerifyOtp,
}: OtpLoginFormProps) {
  const [step, setStep] = React.useState<"PHONE" | "OTP">("PHONE");
  const [phone, setPhone] = React.useState("");
  const [otp, setOtp] = React.useState("");
  const [ownerName, setOwnerName] = React.useState("");
  const [libraryName, setLibraryName] = React.useState("");
  const [submitting, setSubmitting] = React.useState(false);
  const [error, setError] = React.useState<string | null>(null);

  const otpFormRef = React.useRef<HTMLFormElement>(null);
  const otpAbortRef = React.useRef<AbortController | null>(null);

  const stopWebOtp = React.useCallback(() => {
    if (otpAbortRef.current) {
      otpAbortRef.current.abort();
      otpAbortRef.current = null;
    }
  }, []);

  React.useEffect(() => {
    if (step !== "OTP") {
      stopWebOtp();
      return;
    }
    if (typeof window === "undefined" || !("OTPCredential" in window)) {
      return;
    }

    stopWebOtp();
    const ac = new AbortController();
    otpAbortRef.current = ac;

    (
      navigator.credentials as CredentialsContainer & {
        get: (opts: unknown) => Promise<{ code?: string } | null>;
      }
    )
      .get({ otp: { transport: ["sms"] }, signal: ac.signal })
      .then((cred) => {
        if (cred?.code) {
          setOtp(cred.code);
          otpFormRef.current?.requestSubmit();
        }
      })
      .catch((err: unknown) => {
        if (err instanceof DOMException && err.name === "AbortError") {
          return;
        }
      });

    return () => {
      ac.abort();
    };
  }, [step, stopWebOtp]);

  const handleSendOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanedPhone = phone.replace(/\D/g, "").slice(-10);
    if (!/^[6-9]\d{9}$/.test(cleanedPhone)) {
      setError("Enter a valid 10-digit Indian mobile number.");
      return;
    }
    setPhone(cleanedPhone);
    setError(null);
    setSubmitting(true);
    try {
      await onSendOtp(cleanedPhone);
      setStep("OTP");
    } catch (err) {
      setError(err instanceof ApiError ? err.detail : "Unable to send OTP");
    } finally {
      setSubmitting(false);
    }
  };

  const handleVerifyOtp = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleanedOtp = otp.replace(/\D/g, "");
    if (cleanedOtp.length !== 6) {
      setError("Enter the 6-digit OTP code.");
      return;
    }
    stopWebOtp();
    setError(null);
    setSubmitting(true);
    try {
      await onVerifyOtp({
        phone,
        otp: cleanedOtp,
        ownerName: ownerName.trim() || undefined,
        libraryName: libraryName.trim() || undefined,
      });
    } catch (err) {
      setError(err instanceof ApiError ? err.detail : "OTP verification failed");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-7 shadow-sm">
      <h1 className="text-2xl font-semibold tracking-tight text-slate-900">{title}</h1>
      <p className="mt-1.5 text-sm text-slate-600">{subtitle}</p>

      {error ? (
        <div
          role="alert"
          className="mt-4 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-red-800"
        >
          {error}
        </div>
      ) : null}

      {step === "PHONE" ? (
        <form onSubmit={handleSendOtp} method="POST" className="mt-5 space-y-4">
          <div>
            <Label htmlFor="login-phone">Mobile Number (India +91)</Label>
            <p id="login-phone-hint" className="mb-1.5 text-xs text-slate-500">
              Enter your 10-digit Indian mobile number to receive a 6-digit OTP.
            </p>
            <Input
              id="login-phone"
              name="phone"
              type="tel"
              inputMode="tel"
              autoComplete="tel"
              placeholder="9876543210"
              aria-describedby="login-phone-hint"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              required
            />
          </div>

          {showSignupFields ? (
            <>
              <div>
                <Label htmlFor="owner-name">Your Name (New Library Sign-up)</Label>
                <Input
                  id="owner-name"
                  name="ownerName"
                  type="text"
                  autoComplete="name"
                  placeholder="Optional for existing accounts"
                  value={ownerName}
                  onChange={(e) => setOwnerName(e.target.value)}
                />
              </div>
              <div>
                <Label htmlFor="library-name">Library / Reading Room Name</Label>
                <Input
                  id="library-name"
                  name="libraryName"
                  type="text"
                  placeholder="e.g., Saraswati Study Hall"
                  value={libraryName}
                  onChange={(e) => setLibraryName(e.target.value)}
                />
              </div>
            </>
          ) : null}

          <Button type="submit" variant="primary" className="w-full" disabled={submitting}>
            {submitting ? "Sending OTP..." : "Send OTP"}
          </Button>
        </form>
      ) : (
        <form ref={otpFormRef} onSubmit={handleVerifyOtp} method="POST" className="mt-5 space-y-4">
          <div>
            <Label htmlFor="otp-input">Verification Code</Label>
            <p id="otp-format-hint" className="mb-1.5 text-xs text-slate-500">
              Enter the 6-digit code sent to {phone}.
            </p>
            <Input
              id="otp-input"
              name="otp"
              type="text"
              inputMode="numeric"
              autoComplete="one-time-code"
              pattern="\d{6}"
              maxLength={6}
              aria-describedby="otp-format-hint"
              value={otp}
              onChange={(e) => setOtp(e.target.value.replace(/\D/g, "").slice(0, 6))}
              className="font-mono text-lg tracking-[0.35em]"
              required
              autoFocus
            />
          </div>

          <Button type="submit" variant="primary" className="w-full" disabled={submitting}>
            {submitting ? "Verifying..." : "Verify & Continue"}
          </Button>

          <div className="flex items-center justify-between text-xs">
            <button
              type="button"
              onClick={() => {
                stopWebOtp();
                setStep("PHONE");
                setOtp("");
                setError(null);
              }}
              className="text-slate-600 hover:text-slate-900 underline cursor-pointer"
            >
              Change number
            </button>
            <button
              type="button"
              disabled={submitting}
              onClick={async () => {
                setError(null);
                try {
                  await onSendOtp(phone);
                } catch (err) {
                  setError(err instanceof ApiError ? err.detail : "Could not resend OTP");
                }
              }}
              className="font-medium text-blue-600 hover:text-blue-700 cursor-pointer"
            >
              Resend OTP
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
