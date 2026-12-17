"use client";

import * as React from "react";
import Link from "next/link";
import { Check, MessageSquare, Sparkles } from "lucide-react";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";

type BracketId = "1_50" | "51_100" | "101_200" | "201_plus";
type Cycle = "MONTHLY" | "YEARLY";

interface BracketSpec {
  id: BracketId;
  label: string;
  rangeText: string;
  sampleSeats: number;
  basic: { monthly: number; yearly: number; wa: number };
  mini: { monthly: number; yearly: number; wa: number };
  pro: { monthly: number; yearly: number; wa: number };
}

const BRACKETS: BracketSpec[] = [
  {
    id: "1_50",
    label: "1–50 Seats",
    rangeText: "Small boutique reading rooms",
    sampleSeats: 40,
    basic: { monthly: 59, yearly: 590, wa: 0 },
    mini: { monthly: 159, yearly: 1590, wa: 200 },
    pro: { monthly: 349, yearly: 3490, wa: 300 },
  },
  {
    id: "51_100",
    label: "51–100 Seats",
    rangeText: "Growing city study halls",
    sampleSeats: 80,
    basic: { monthly: 99, yearly: 990, wa: 0 },
    mini: { monthly: 199, yearly: 1990, wa: 400 },
    pro: { monthly: 399, yearly: 3990, wa: 600 },
  },
  {
    id: "101_200",
    label: "101–200 Seats",
    rangeText: "High-density coaching hub libraries",
    sampleSeats: 150,
    basic: { monthly: 149, yearly: 1490, wa: 0 },
    mini: { monthly: 269, yearly: 2690, wa: 800 },
    pro: { monthly: 499, yearly: 4990, wa: 1200 },
  },
  {
    id: "201_plus",
    label: "201+ Seats",
    rangeText: "Multi-floor mega libraries & franchises",
    sampleSeats: 240,
    basic: { monthly: 199, yearly: 1990, wa: 0 },
    mini: { monthly: 349, yearly: 3490, wa: 1200 },
    pro: { monthly: 599, yearly: 5990, wa: 1800 },
  },
];

export function resolveBracketForSeatCount(seats: number): BracketSpec {
  if (seats <= 50) return BRACKETS[0]!;
  if (seats <= 100) return BRACKETS[1]!;
  if (seats <= 200) return BRACKETS[2]!;
  return BRACKETS[3]!;
}

export function SeatBracketPricingSection() {
  const [cycle, setCycle] = React.useState<Cycle>("YEARLY");
  const [seatCount, setSeatCount] = React.useState<number>(80);
  const sliderRef = React.useRef<HTMLInputElement>(null);

  React.useEffect(() => {
    const el = sliderRef.current;
    if (!el) return;
    el.style.setProperty("--attr-min", el.min || "10");
    el.style.setProperty("--attr-max", el.max || "250");
    el.style.setProperty("--control-value", String(seatCount));
  }, [seatCount]);

  const activeBracket = resolveBracketForSeatCount(seatCount);

  const cards = [
    {
      name: "Basic",
      tagline: "Replace paper registers cleanly",
      spec: activeBracket.basic,
      popular: false,
      features: [
        "1 Library Branch & 1 Owner Login",
        "Shift-overlap clash-free seat map",
        "Fixed + Floating student admissions",
        "QR Self-Registration & Student PWA",
        "Free ₹0 in-app broadcast notices",
        "0 WhatsApp Utility templates",
      ],
    },
    {
      name: "Mini",
      tagline: "Automate receipts & expense P&L",
      spec: activeBracket.mini,
      popular: false,
      features: [
        "Everything in Basic",
        `${activeBracket.mini.wa} WhatsApp Utility messages/mo included`,
        "Instant PDF fee receipts on WhatsApp",
        "Pending fee due alerts (max 2 WA/student/mo)",
        "Expense tracker + Daily Profit Report",
        "CSV & branded PDF financial exports",
      ],
    },
    {
      name: "Pro",
      tagline: "Zero leakage & multi-branch scale",
      spec: activeBracket.pro,
      popular: true,
      features: [
        "Unlimited Branches & Staff RBAC operators",
        `${activeBracket.pro.wa} WhatsApp Utility messages/mo included`,
        "Automated pre-expiry alerts (1–3 days before due)",
        "WhatsApp due & renewal reminders (3 WA/student/mo)",
        "Priority multi-branch revenue comparisons",
        "Included FREE for 30 days on every new signup",
      ],
    },
  ];

  return (
    <section id="pricing" className="mx-auto max-w-7xl px-4 py-14 sm:px-6">
      <div className="mx-auto max-w-3xl text-center">
        <Badge variant="info" className="mb-3 px-3 py-1">
          Transparent Seat-Bracket SaaS Pricing
        </Badge>
        <h2 className="text-3xl font-bold tracking-tight text-slate-900 sm:text-4xl">
          One Predictable Bracket Price — Not Per-Student Penalties
        </h2>
        <p className="mt-3 text-base text-slate-600">
          Run morning, afternoon, evening, and night shifts on the same seats without paying per student record.
        </p>

        {/* Billing Cycle Toggle */}
        <div className="mt-6 inline-flex items-center rounded-xl border border-slate-200 bg-slate-100 p-1">
          <button
            type="button"
            onClick={() => setCycle("MONTHLY")}
            aria-pressed={cycle === "MONTHLY"}
            className={`min-h-11 rounded-lg px-5 py-2 text-sm font-semibold transition-colors cursor-pointer ${
              cycle === "MONTHLY" ? "bg-white text-slate-900 shadow-xs" : "text-slate-600"
            }`}
          >
            Monthly Billing
          </button>
          <button
            type="button"
            onClick={() => setCycle("YEARLY")}
            aria-pressed={cycle === "YEARLY"}
            className={`min-h-11 rounded-lg px-5 py-2 text-sm font-semibold transition-colors cursor-pointer ${
              cycle === "YEARLY" ? "bg-blue-600 text-white shadow-xs" : "text-slate-600"
            }`}
          >
            Yearly (Save ~17% · 2 Months Free)
          </button>
        </div>
      </div>

      {/* Seat Slider + Bracket Pills */}
      <div className="mx-auto mt-10 max-w-3xl rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <label htmlFor="seat-bracket-slider" className="text-sm font-semibold text-slate-900">
            Select Total Seats in Your Library:{" "}
            <span className="text-lg font-bold text-blue-600">
              {seatCount >= 201 ? `${seatCount} (201+ Bracket)` : `${seatCount} Seats (${activeBracket.label})`}
            </span>
          </label>
          <span className="text-xs text-slate-500">{activeBracket.rangeText}</span>
        </div>

        <input
          ref={sliderRef}
          id="seat-bracket-slider"
          type="range"
          min={10}
          max={250}
          step={5}
          value={seatCount}
          aria-valuetext={`${seatCount} seats, ${activeBracket.label} bracket`}
          onChange={(e) => setSeatCount(Number(e.target.value))}
          className="brand-slider mt-3"
        />

        <div className="mt-3 grid grid-cols-2 gap-2 sm:grid-cols-4">
          {BRACKETS.map((b) => {
            const active = b.id === activeBracket.id;
            return (
              <button
                key={b.id}
                type="button"
                onClick={() => setSeatCount(b.sampleSeats)}
                aria-pressed={active}
                className={`min-h-11 rounded-xl border px-3 py-2 text-xs font-semibold transition-colors cursor-pointer ${
                  active
                    ? "border-blue-600 bg-blue-50 text-blue-800"
                    : "border-slate-200 text-slate-600 hover:bg-slate-50"
                }`}
              >
                {b.label}
              </button>
            );
          })}
        </div>
      </div>

      {/* 3 Plan Cards */}
      <div className="mt-10 grid grid-cols-1 gap-6 lg:grid-cols-3">
        {cards.map((plan) => {
          const totalDisplay = cycle === "YEARLY" ? plan.spec.yearly : plan.spec.monthly;
          const perMonthEquivalent =
            cycle === "YEARLY" ? Math.round(plan.spec.yearly / 12) : plan.spec.monthly;

          return (
            <Card
              key={plan.name}
              className={`relative flex flex-col justify-between ${
                plan.popular ? "border-2 border-blue-600 shadow-lg" : "border-slate-200"
              }`}
            >
              <CardHeader>
                <div className="flex items-center justify-between gap-2">
                  <CardTitle className="text-xl">{plan.name}</CardTitle>
                  {plan.popular ? (
                    <Badge variant="info" className="gap-1">
                      <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
                      Most Popular
                    </Badge>
                  ) : null}
                </div>
                <p className="text-sm text-slate-500">{plan.tagline}</p>

                <div className="pt-4">
                  <div className="flex items-baseline gap-1.5">
                    <span className="text-4xl font-extrabold text-slate-900">₹{totalDisplay}</span>
                    <span className="text-sm font-medium text-slate-500">
                      /{cycle === "YEARLY" ? "year" : "month"} + GST
                    </span>
                  </div>
                  {cycle === "YEARLY" ? (
                    <p className="mt-1 text-xs font-medium text-emerald-700">
                      Effective ₹{perMonthEquivalent}/month (2 months free)
                    </p>
                  ) : (
                    <p className="mt-1 text-xs text-slate-500">
                      Or ₹{plan.spec.yearly}/year billed annually
                    </p>
                  )}
                </div>

                <div className="mt-3 flex items-center gap-2 rounded-lg bg-slate-50 px-3 py-2 text-xs font-medium text-slate-700">
                  <MessageSquare className="h-4 w-4 text-emerald-600 shrink-0" aria-hidden="true" />
                  <span>
                    {plan.spec.wa > 0
                      ? `${plan.spec.wa} WhatsApp Utility msgs / month included`
                      : "In-app PWA announcements included (₹0)"}
                  </span>
                </div>
              </CardHeader>

              <CardContent className="flex flex-1 flex-col justify-between gap-6">
                <ul className="space-y-2.5 text-sm text-slate-700">
                  {plan.features.map((feat) => (
                    <li key={feat} className="flex items-start gap-2">
                      <Check className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
                      <span>{feat}</span>
                    </li>
                  ))}
                </ul>

                <Link
                  href="/login"
                  aria-label={`Start 30-Day Free Pro Trial — ${plan.name} plan`}
                  className={`inline-flex min-h-11 w-full items-center justify-center rounded-xl px-4 py-2.5 text-sm font-semibold transition-colors ${
                    plan.popular
                      ? "bg-blue-600 text-white hover:bg-blue-700"
                      : "border border-slate-300 bg-white text-slate-900 hover:bg-slate-50"
                  }`}
                >
                  Start 30-Day Free Pro Trial
                </Link>
              </CardContent>
            </Card>
          );
        })}
      </div>
    </section>
  );
}
