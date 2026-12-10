"use client";

import * as React from "react";
import Link from "next/link";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Check, CreditCard, Globe, MessageSquare } from "lucide-react";
import { apiFetch, ApiError } from "@/lib/api";
import type { BillingCycle, PlanTier, ProfileResponse, SeatBracket } from "@/lib/types";
import { formatDateShort, formatInr } from "@/lib/utils";
import { INDIAN_LANGUAGES, type SupportedLocale, useAppLocale } from "@/i18n/I18nProvider";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { NativeDialog } from "@/components/ui/dialog";
import { useToast } from "@/components/ui/toast";

interface PricingQuote {
  planTier: PlanTier;
  billingCycle: BillingCycle;
  seatBracket: SeatBracket;
  totalActiveSeats: number;
  amountInr: number;
  monthlyEquivalentInr: number;
  waMonthlyQuota: number;
  perStudentMonthlyWaCap: number;
}

interface CheckoutSessionResponse {
  invoiceId: string;
  gatewayOrderId: string;
  razorpayKeyId: string;
  subtotalInr: number;
  gstInr: number;
  totalInr: number;
  amountPaise: number;
  planTier: PlanTier;
  billingCycle: BillingCycle;
  seatBracket: SeatBracket;
}

interface InvoiceRecord {
  id: string;
  planTier: PlanTier;
  billingCycle: BillingCycle;
  seatBracket: SeatBracket;
  seatCountSnapshot: number;
  amountInr: number;
  gstInr: number;
  totalInr: number;
  gateway: string;
  gatewayOrderId: string | null;
  gatewayPaymentId: string | null;
  periodStart: string;
  periodEnd: string;
  status: string;
  createdAt: string;
}

const PLAN_FEATURES: Record<Exclude<PlanTier, "TRIAL">, string[]> = {
  BASIC: [
    "1 Branch, 1 Admin Login",
    "Unlimited Fixed & Floating Students",
    "Interactive Seat Map & Shift Engine",
    "Free In-App Announcements & QR Check-in",
  ],
  MINI: [
    "Everything in Basic + GST & PDF Invoices",
    "Expense Tracker & Daily Profit Reports",
    "WhatsApp Utility Receipts & Due Alerts",
    "Strict monthly WhatsApp quota per seat bracket",
  ],
  PRO: [
    "Unlimited Branches & Granular Staff RBAC",
    "Automated Pre-Expiry WhatsApp Alerts (1–3 days)",
    "Priority Multi-Branch Analytics",
    "Highest monthly WhatsApp quota + CSV/PDF exports",
  ],
};

export default function SettingsPage() {
  const { notify } = useToast();
  const queryClient = useQueryClient();
  const { locale, setLocale } = useAppLocale();

  const [upgradeOpen, setUpgradeOpen] = React.useState(false);
  const [selectedTier, setSelectedTier] = React.useState<Exclude<PlanTier, "TRIAL">>("PRO");
  const [selectedCycle, setSelectedCycle] = React.useState<BillingCycle>("YEARLY");
  const [checkoutData, setCheckoutData] = React.useState<CheckoutSessionResponse | null>(null);
  const [checkingOut, setCheckingOut] = React.useState(false);

  const profileQuery = useQuery({
    queryKey: ["profile"],
    queryFn: () => apiFetch<ProfileResponse>("/api/v1/profile"),
  });

  const invoicesQuery = useQuery({
    queryKey: ["subscription-invoices"],
    queryFn: () => apiFetch<InvoiceRecord[]>("/api/v1/settings/subscription/invoices"),
    retry: false,
  });

  const quoteQuery = useQuery({
    queryKey: ["subscription-quote", selectedTier, selectedCycle],
    queryFn: () =>
      apiFetch<PricingQuote>(
        `/api/v1/settings/subscription/quote?planTier=${selectedTier}&billingCycle=${selectedCycle}`
      ),
    enabled: upgradeOpen,
  });

  const handleCheckout = async () => {
    setCheckingOut(true);
    try {
      const session = await apiFetch<CheckoutSessionResponse>(
        "/api/v1/settings/subscription/checkout",
        {
          method: "POST",
          body: JSON.stringify({
            planTier: selectedTier,
            billingCycle: selectedCycle,
          }),
        }
      );
      setCheckoutData(session);
      notify(`Created payment order ${session.gatewayOrderId}`);
      await queryClient.invalidateQueries({ queryKey: ["subscription-invoices"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Checkout creation failed", "error");
    } finally {
      setCheckingOut(false);
    }
  };

  const profile = profileQuery.data;
  const waPct =
    profile && profile.waMonthlyQuota > 0
      ? Math.min(100, Math.round((profile.waMonthlyUsed / profile.waMonthlyQuota) * 100))
      : 0;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold text-slate-900">Settings, Subscription &amp; Localization</h1>
        <p className="text-sm text-slate-500">
          Manage your seat-bracket billing plan, WhatsApp Utility quota, invoices &amp; UI language
        </p>
      </div>

      {/* Top Grid: Active Plan + WhatsApp Quota */}
      <div id="plans" className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader className="flex flex-row items-start justify-between gap-2">
            <div>
              <CardTitle>Active Subscription Plan</CardTitle>
              <p className="mt-1 text-xs text-slate-500">{profile?.organizationName ?? "Library"}</p>
            </div>
            <Badge
              variant={
                profile?.subscriptionStatus === "ACTIVE" || profile?.subscriptionStatus === "TRIALING"
                  ? "success"
                  : "warning"
              }
            >
              {profile?.subscriptionStatus ?? "..."}
            </Badge>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="flex flex-wrap items-center gap-3">
              <span className="rounded-xl bg-blue-50 px-3.5 py-2 text-lg font-bold text-blue-700">
                {profile?.planTier ?? "TRIAL"}
              </span>
              <span className="text-sm text-slate-600">
                Seat Bracket:{" "}
                <strong className="text-slate-900">
                  {profile?.seatBracket === "SEATS_201_PLUS"
                    ? "201+"
                    : (profile?.seatBracket?.replace("SEATS_", "").replace("_", "–") ?? "1–50")}{" "}
                  seats
                </strong>
              </span>
            </div>

            {profile?.trialEndsAt ? (
              <p className="text-sm text-slate-600">
                30-Day Pro Trial valid through{" "}
                <strong className="text-slate-900">{formatDateShort(profile.trialEndsAt)}</strong>
              </p>
            ) : null}

            <div className="flex flex-wrap gap-2 pt-2">
              <Button
                variant="primary"
                onClick={() => {
                  setCheckoutData(null);
                  setUpgradeOpen(true);
                }}
              >
                <CreditCard className="h-4 w-4" />
                Renew / Upgrade Plan
              </Button>
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between gap-2">
            <CardTitle>WhatsApp Utility Quota</CardTitle>
            <MessageSquare className="h-4 w-4 text-slate-400" />
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="flex items-end justify-between">
              <p className="text-2xl font-bold text-slate-900">
                {profile?.waMonthlyUsed ?? 0}{" "}
                <span className="text-sm font-normal text-slate-500">
                  / {profile?.waMonthlyQuota ?? 0} messages
                </span>
              </p>
              <span className="text-xs font-medium text-slate-500">{waPct}% used this cycle</span>
            </div>
            <div className="h-3 w-full overflow-hidden rounded-full bg-slate-100">
              <div
                className={`h-full transition-all ${
                  waPct > 85 ? "bg-amber-500" : "bg-emerald-600"
                }`}
                style={{ width: `${waPct}%` }}
              />
            </div>
            <p className="text-xs text-slate-500">
              Utility receipts, due reminders &amp; expiry notices cost ₹0.1357/msg incl. GST internally.
              Broadcast announcements in{" "}
              <Link href="/dashboard/messages" className="text-blue-600 underline">
                Messages
              </Link>{" "}
              are always ₹0 free via PWA.
            </p>
          </CardContent>
        </Card>
      </div>

      {/* Language Switcher */}
      <Card>
        <CardHeader className="flex flex-row items-center gap-2">
          <Globe className="h-4 w-4 text-blue-600" />
          <CardTitle>Display Language (9 Indian Languages)</CardTitle>
        </CardHeader>
        <CardContent>
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-5">
            {INDIAN_LANGUAGES.map((lang) => (
              <button
                key={lang.code}
                type="button"
                onClick={() => {
                  setLocale(lang.code as SupportedLocale);
                  notify(`Language switched to ${lang.nativeLabel}`);
                }}
                className={`flex min-h-12 flex-col items-start justify-center rounded-xl border px-3 py-2 text-left transition-colors cursor-pointer ${
                  locale === lang.code
                    ? "border-blue-600 bg-blue-50 text-blue-900"
                    : "border-slate-200 hover:bg-slate-50"
                }`}
              >
                <span className="text-sm font-semibold">{lang.nativeLabel}</span>
                <span className="text-xs text-slate-500">{lang.englishName}</span>
              </button>
            ))}
          </div>
        </CardContent>
      </Card>

      {/* Subscription Invoice History */}
      <Card>
        <CardHeader>
          <CardTitle>SaaS Subscription Invoice History</CardTitle>
        </CardHeader>
        <CardContent className="p-0">
          {invoicesQuery.error instanceof ApiError && invoicesQuery.error.status === 403 ? (
            <p className="p-6 text-sm text-amber-800">{invoicesQuery.error.detail}</p>
          ) : (
            <div
              className="table-wrapper"
              role="region"
              tabIndex={0}
              aria-label="Subscription invoices history"
            >
              <table className="w-full border-collapse text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500">
                  <tr>
                    <th scope="col" className="px-4 py-3 font-semibold">Date</th>
                    <th scope="col" className="px-4 py-3 font-semibold">Plan &amp; Cycle</th>
                    <th scope="col" className="px-4 py-3 font-semibold">Seat Bracket</th>
                    <th scope="col" className="px-4 py-3 font-semibold">Gateway Order</th>
                    <th scope="col" className="px-4 py-3 font-semibold text-right">Subtotal</th>
                    <th scope="col" className="px-4 py-3 font-semibold text-right">GST (18%)</th>
                    <th scope="col" className="px-4 py-3 font-semibold text-right">Total</th>
                    <th scope="col" className="px-4 py-3 font-semibold">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {(invoicesQuery.data ?? []).length > 0 ? (
                    (invoicesQuery.data ?? []).map((inv) => (
                      <tr key={inv.id} className="hover:bg-slate-50">
                        <td className="whitespace-nowrap px-4 py-3 text-slate-600">
                          {formatDateShort(inv.createdAt)}
                        </td>
                        <td className="px-4 py-3 font-medium text-slate-900">
                          {inv.planTier} · {inv.billingCycle}
                        </td>
                        <td className="px-4 py-3 text-slate-600">
                          {inv.seatBracket.replace("SEATS_", "").replace("_", "–")} ({inv.seatCountSnapshot} seats)
                        </td>
                        <td className="px-4 py-3 font-mono text-xs text-slate-600">
                          {inv.gatewayOrderId ?? "-"}
                        </td>
                        <td className="px-4 py-3 text-right">{formatInr(inv.amountInr)}</td>
                        <td className="px-4 py-3 text-right text-slate-600">{formatInr(inv.gstInr)}</td>
                        <td className="px-4 py-3 text-right font-semibold text-slate-900">
                          {formatInr(inv.totalInr)}
                        </td>
                        <td className="px-4 py-3">
                          <Badge
                            variant={
                              inv.status === "PAID"
                                ? "success"
                                : inv.status === "FAILED"
                                  ? "danger"
                                  : "warning"
                            }
                          >
                            {inv.status}
                          </Badge>
                        </td>
                      </tr>
                    ))
                  ) : (
                    <tr>
                      <td colSpan={8} className="px-4 py-8 text-center text-slate-400">
                        No subscription invoices generated yet.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>

      {/* Renew / Upgrade Seat-Bracket Pricing Modal */}
      <NativeDialog
        open={upgradeOpen}
        onClose={() => setUpgradeOpen(false)}
        title="Renew or Upgrade Library Plan"
        description="Pricing scales automatically by total active seats across your branches."
        size="xl"
      >
        <div className="space-y-5">
          {/* Cycle Toggle */}
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="inline-flex rounded-xl border border-slate-200 p-1">
              <button
                type="button"
                onClick={() => setSelectedCycle("MONTHLY")}
                className={`min-h-10 rounded-lg px-4 py-1.5 text-sm font-medium cursor-pointer ${
                  selectedCycle === "MONTHLY" ? "bg-blue-600 text-white" : "text-slate-600"
                }`}
              >
                Monthly
              </button>
              <button
                type="button"
                onClick={() => setSelectedCycle("YEARLY")}
                className={`min-h-10 rounded-lg px-4 py-1.5 text-sm font-medium cursor-pointer ${
                  selectedCycle === "YEARLY" ? "bg-blue-600 text-white" : "text-slate-600"
                }`}
              >
                Yearly (2 Months Free)
              </button>
            </div>

            {quoteQuery.data ? (
              <Badge variant="info" className="text-xs px-3 py-1">
                Active Seats Detected: {quoteQuery.data.totalActiveSeats} (
                {quoteQuery.data.seatBracket.replace("SEATS_", "").replace("_", "–")} Bracket)
              </Badge>
            ) : null}
          </div>

          {/* 3 Plan Tier Selector Cards */}
          <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
            {(["BASIC", "MINI", "PRO"] as const).map((tier) => {
              const selected = selectedTier === tier;
              return (
                <button
                  key={tier}
                  type="button"
                  onClick={() => {
                    setSelectedTier(tier);
                    setCheckoutData(null);
                  }}
                  className={`flex flex-col justify-between rounded-xl border p-4 text-left transition-all cursor-pointer ${
                    selected
                      ? "border-blue-600 bg-blue-50/50 ring-2 ring-blue-600/20"
                      : "border-slate-200 hover:border-slate-300"
                  }`}
                >
                  <div>
                    <div className="flex items-center justify-between">
                      <span className="text-base font-bold text-slate-900">{tier}</span>
                      {tier === "PRO" ? <Badge variant="purple">Recommended</Badge> : null}
                    </div>
                    <ul className="mt-3 space-y-2 text-xs text-slate-600">
                      {PLAN_FEATURES[tier].map((feat) => (
                        <li key={feat} className="flex items-start gap-1.5">
                          <Check className="mt-0.5 h-3.5 w-3.5 shrink-0 text-emerald-600" />
                          <span>{feat}</span>
                        </li>
                      ))}
                    </ul>
                  </div>
                </button>
              );
            })}
          </div>

          {/* Live Server Quote Summary */}
          {quoteQuery.data ? (
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 text-sm">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <p className="font-semibold text-slate-900">
                    {quoteQuery.data.planTier} ({quoteQuery.data.billingCycle}) ·{" "}
                    {quoteQuery.data.waMonthlyQuota} WA messages / month
                  </p>
                  <p className="text-xs text-slate-500">
                    Effective {formatInr(quoteQuery.data.monthlyEquivalentInr)}/mo excl. 18% GST
                  </p>
                </div>
                <p className="text-xl font-bold text-blue-700">
                  {formatInr(quoteQuery.data.amountInr)}
                  <span className="text-xs font-normal text-slate-500"> + GST</span>
                </p>
              </div>
            </div>
          ) : null}

          {checkoutData ? (
            <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-950">
              <p className="font-semibold">Checkout Session Ready</p>
              <p className="mt-1 text-xs">
                Order ID: <span className="font-mono">{checkoutData.gatewayOrderId}</span> · Subtotal{" "}
                {formatInr(checkoutData.subtotalInr)} + 18% GST ({formatInr(checkoutData.gstInr)}) ={" "}
                <strong>{formatInr(checkoutData.totalInr)}</strong>
              </p>
            </div>
          ) : null}

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="outline" onClick={() => setUpgradeOpen(false)}>
              Close
            </Button>
            <Button variant="primary" disabled={checkingOut} onClick={handleCheckout}>
              {checkingOut ? "Creating Order..." : "Create Razorpay Order"}
            </Button>
          </div>
        </div>
      </NativeDialog>
    </div>
  );
}
