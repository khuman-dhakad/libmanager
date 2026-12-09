"use client";

import * as React from "react";
import { useTranslations } from "next-intl";
import {
  BadgeCheck,
  CalendarClock,
  Camera,
  Download,
  LogOut,
  Megaphone,
  QrCode,
  Receipt,
} from "lucide-react";
import {
  apiFetch,
  ApiError,
  getStudentAccessToken,
  setStudentAccessToken,
} from "@/lib/api";
import { formatDateShort, formatInr, todayIsoDate } from "@/lib/utils";
import { INDIAN_LANGUAGES, type SupportedLocale, useAppLocale } from "@/i18n/I18nProvider";
import { OtpLoginForm } from "@/components/auth/OtpLoginForm";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input, Label } from "@/components/ui/form-controls";
import { useToast } from "@/components/ui/toast";

interface StudentIdCard {
  studentId: string;
  memberCode: string;
  name: string;
  phone: string;
  branchName: string;
  enrollmentType: "FIXED" | "FLOATING";
  status: string;
  endDate: string | null;
  seatCode: string;
  shiftSummary: string;
}

interface StudentReceipt {
  id: string;
  receiptNumber: string;
  transactionType: string;
  totalFee: number;
  amountPaid: number;
  feeDue: number;
  paymentMode: string;
  paymentDate: string;
  receiptPdfKey: string | null;
}

interface StudentAnnouncement {
  id: string;
  audienceSegment: string;
  title: string;
  body: string;
  createdAt: string;
}

export default function StudentPwaPage() {
  const tPortal = useTranslations("portal");
  const { notify } = useToast();
  const { locale, setLocale } = useAppLocale();

  const [authed, setAuthed] = React.useState(false);
  const [checkingAuth, setCheckingAuth] = React.useState(true);
  const [idCard, setIdCard] = React.useState<StudentIdCard | null>(null);
  const [receipts, setReceipts] = React.useState<StudentReceipt[]>([]);
  const [announcements, setAnnouncements] = React.useState<StudentAnnouncement[]>([]);
  const [qrToken, setQrToken] = React.useState("");
  const [checkingIn, setCheckingIn] = React.useState(false);
  const [lastCheckInAt, setLastCheckInAt] = React.useState<string | null>(null);

  const loadPortalData = React.useCallback(async () => {
    try {
      const [me, rec, ann] = await Promise.all([
        apiFetch<StudentIdCard>("/api/v1/student-portal/me", {
          studentAuth: true,
          skipAuthRefresh: true,
        }),
        apiFetch<StudentReceipt[]>("/api/v1/student-portal/receipts", {
          studentAuth: true,
          skipAuthRefresh: true,
        }),
        apiFetch<StudentAnnouncement[]>("/api/v1/student-portal/announcements", {
          studentAuth: true,
          skipAuthRefresh: true,
        }),
      ]);
      setIdCard(me);
      setReceipts(rec);
      setAnnouncements(ann);
      setAuthed(true);
    } catch {
      setStudentAccessToken(null);
      setAuthed(false);
    } finally {
      setCheckingAuth(false);
    }
  }, []);

  React.useEffect(() => {
    const token = getStudentAccessToken();
    if (!token) {
      setCheckingAuth(false);
      return;
    }
    void loadPortalData();
  }, [loadPortalData]);

  const handleQrCheckIn = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!qrToken.trim()) return;
    setCheckingIn(true);
    try {
      const log = await apiFetch<{ checkInAt: string }>("/api/v1/student-portal/check-in", {
        method: "POST",
        studentAuth: true,
        skipAuthRefresh: true,
        body: JSON.stringify({
          shiftId: null,
          qrToken: qrToken.trim(),
        }),
      });
      setLastCheckInAt(log.checkInAt);
      setQrToken("");
      notify("Attendance checked in successfully");
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Invalid QR check-in code", "error");
    } finally {
      setCheckingIn(false);
    }
  };

  const handleDownloadReceipt = async (paymentId: string) => {
    try {
      const res = await apiFetch<{ url: string }>(
        `/api/v1/student-portal/receipts/${paymentId}/download`,
        {
          studentAuth: true,
          skipAuthRefresh: true,
        }
      );
      window.open(res.url, "_blank", "noopener,noreferrer");
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Receipt PDF unavailable yet", "error");
    }
  };

  const handleLogout = () => {
    setStudentAccessToken(null);
    setAuthed(false);
    setIdCard(null);
    setReceipts([]);
    setAnnouncements([]);
    setQrToken("");
    setLastCheckInAt(null);
  };

  const idEndDate = idCard?.endDate ?? null;
  const daysRemaining = React.useMemo(() => {
    if (!idEndDate) return null;
    const end = new Date(`${idEndDate}T00:00:00Z`).getTime();
    const today = new Date(`${todayIsoDate()}T00:00:00Z`).getTime();
    return Math.ceil((end - today) / (1000 * 60 * 60 * 24));
  }, [idEndDate]);

  if (checkingAuth) {
    return (
      <main className="flex min-h-dvh items-center justify-center bg-slate-50 p-4">
        <p className="text-sm text-slate-500">Loading Student Portal...</p>
      </main>
    );
  }

  if (!authed) {
    return (
      <main className="flex min-h-dvh items-center justify-center bg-slate-50 px-4 py-10">
        <OtpLoginForm
          title="Student Portal Login"
          subtitle="Sign in with your registered mobile number OTP to view your Digital ID, check in via QR, and download fee receipts."
          onSendOtp={async (phone) => {
            await apiFetch("/api/v1/student-portal/auth/send-otp", {
              method: "POST",
              skipAuthRefresh: true,
              body: JSON.stringify({ phone }),
            });
          }}
          onVerifyOtp={async ({ phone, otp }) => {
            const tokens = await apiFetch<{ accessToken: string }>(
              "/api/v1/student-portal/auth/verify-otp",
              {
                method: "POST",
                skipAuthRefresh: true,
                body: JSON.stringify({ phone, otp }),
              }
            );
            setStudentAccessToken(tokens.accessToken);
            await loadPortalData();
          }}
        />
      </main>
    );
  }

  return (
    <main className="min-h-dvh bg-slate-50 px-4 py-6">
      <div className="mx-auto max-w-2xl space-y-5">
        {/* Top Bar */}
        <header className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h1 className="text-lg font-bold text-slate-900">{idCard?.branchName}</h1>
            <p className="text-xs text-slate-500">Student Self-Service PWA</p>
          </div>
          <div className="flex items-center gap-2">
            <label htmlFor="pwa-lang" className="visually-hidden">
              Select language
            </label>
            <select
              id="pwa-lang"
              value={locale}
              onChange={(e) => setLocale(e.target.value as SupportedLocale)}
              className="min-h-10 rounded-lg border border-slate-300 bg-white px-2.5 text-xs font-medium text-slate-800"
            >
              {INDIAN_LANGUAGES.map((lang) => (
                <option key={lang.code} value={lang.code}>
                  {lang.nativeLabel}
                </option>
              ))}
            </select>
            <Button variant="outline" size="sm" onClick={handleLogout}>
              <LogOut className="h-4 w-4" />
              Logout
            </Button>
          </div>
        </header>

        {/* 1. Digital ID Card */}
        {idCard ? (
          <Card className="overflow-hidden border-0 bg-gradient-to-br from-blue-600 to-indigo-700 text-white shadow-lg">
            <CardContent className="space-y-4 p-6">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <p className="text-xs font-medium uppercase tracking-wider text-blue-100">
                    {tPortal("digitalId")}
                  </p>
                  <h2 className="mt-1 text-2xl font-bold">{idCard.name}</h2>
                  <p className="font-mono text-sm text-blue-100">{idCard.memberCode}</p>
                </div>
                <BadgeCheck className="h-8 w-8 text-emerald-300" />
              </div>

              <div className="grid grid-cols-2 gap-3 rounded-xl bg-white/10 p-3 text-sm backdrop-blur-xs">
                <div>
                  <p className="text-xs text-blue-100">Allocated Seat</p>
                  <p className="font-semibold">{idCard.seatCode}</p>
                </div>
                <div>
                  <p className="text-xs text-blue-100">Shift / Schedule</p>
                  <p className="font-semibold">{idCard.shiftSummary}</p>
                </div>
                <div>
                  <p className="text-xs text-blue-100">Valid Until</p>
                  <p className="font-semibold">{formatDateShort(idCard.endDate)}</p>
                </div>
                <div>
                  <p className="text-xs text-blue-100">Membership Status</p>
                  <p className="font-semibold">{idCard.status}</p>
                </div>
              </div>

              {daysRemaining !== null ? (
                <div className="flex items-center gap-2 text-xs text-blue-50">
                  <CalendarClock className="h-4 w-4" />
                  <span>
                    {daysRemaining >= 0
                      ? `${daysRemaining} days remaining on current subscription`
                      : `Expired ${Math.abs(daysRemaining)} days ago`}
                  </span>
                </div>
              ) : null}
            </CardContent>
          </Card>
        ) : null}

        {/* 2. QR Attendance Check-In */}
        <Card>
          <CardHeader className="flex flex-row items-center gap-2">
            <QrCode className="h-5 w-5 text-blue-600" />
            <CardTitle>{tPortal("qrCheckIn")}</CardTitle>
          </CardHeader>
          <CardContent className="space-y-3">
            <form onSubmit={handleQrCheckIn} className="flex flex-col gap-2 sm:flex-row">
              <div className="flex-1">
                <Label htmlFor="qr-token-input" className="visually-hidden">
                  Desk QR Token
                </Label>
                <Input
                  id="qr-token-input"
                  required
                  placeholder="Enter branch QR code token from desk standee"
                  value={qrToken}
                  onChange={(e) => setQrToken(e.target.value)}
                />
              </div>
              <Button type="submit" variant="primary" disabled={checkingIn}>
                <Camera className="h-4 w-4" />
                {checkingIn ? "Checking in..." : "Check In Now"}
              </Button>
            </form>
            {lastCheckInAt ? (
              <p className="rounded-lg bg-emerald-50 px-3 py-2 text-xs font-medium text-emerald-800">
                Marked present at {new Date(lastCheckInAt).toLocaleTimeString("en-IN")}
              </p>
            ) : null}
          </CardContent>
        </Card>

        {/* 3. Free Library Announcements */}
        <Card>
          <CardHeader className="flex flex-row items-center gap-2">
            <Megaphone className="h-5 w-5 text-violet-600" />
            <CardTitle>{tPortal("announcements")}</CardTitle>
          </CardHeader>
          <CardContent className="space-y-3">
            {announcements.length > 0 ? (
              announcements.map((ann) => (
                <div key={ann.id} className="rounded-xl border border-slate-200 bg-slate-50/70 p-3.5">
                  <div className="flex items-start justify-between gap-2">
                    <h3 className="text-sm font-semibold text-slate-900">{ann.title}</h3>
                    <span className="shrink-0 text-xs text-slate-400">
                      {formatDateShort(ann.createdAt)}
                    </span>
                  </div>
                  <p className="mt-1 text-sm text-slate-600">{ann.body}</p>
                </div>
              ))
            ) : (
              <p className="text-sm text-slate-400">No library announcements yet.</p>
            )}
          </CardContent>
        </Card>

        {/* 4. Fee Receipts */}
        <Card>
          <CardHeader className="flex flex-row items-center gap-2">
            <Receipt className="h-5 w-5 text-emerald-600" />
            <CardTitle>{tPortal("receipts")}</CardTitle>
          </CardHeader>
          <CardContent className="space-y-2.5">
            {receipts.length > 0 ? (
              receipts.map((rec) => (
                <div
                  key={rec.id}
                  className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 p-3.5"
                >
                  <div>
                    <p className="font-mono text-xs font-semibold text-slate-700">
                      {rec.receiptNumber}
                    </p>
                    <p className="text-sm font-medium text-slate-900">
                      {formatInr(rec.amountPaid)} paid ({rec.paymentMode})
                      {rec.feeDue > 0 ? (
                        <Badge variant="warning" className="ml-2">
                          Due {formatInr(rec.feeDue)}
                        </Badge>
                      ) : null}
                    </p>
                    <p className="text-xs text-slate-500">
                      {rec.transactionType.replace("_", " ")} · {formatDateShort(rec.paymentDate)}
                    </p>
                  </div>
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => handleDownloadReceipt(rec.id)}
                  >
                    <Download className="h-4 w-4" />
                    PDF
                  </Button>
                </div>
              ))
            ) : (
              <p className="text-sm text-slate-400">No payment receipts found.</p>
            )}
          </CardContent>
        </Card>
      </div>
    </main>
  );
}
