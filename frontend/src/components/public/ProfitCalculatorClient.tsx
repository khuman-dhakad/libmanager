"use client";

import * as React from "react";
import Link from "next/link";
import { Calculator, TrendingUp } from "lucide-react";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input, Label } from "@/components/ui/form-controls";
import { resolveBracketForSeatCount } from "@/components/public/SeatBracketPricingSection";
import { formatInr } from "@/lib/utils";

export function ProfitCalculatorClient() {
  const [totalSeats, setTotalSeats] = React.useState(80);
  const [occupancyPct, setOccupancyPct] = React.useState(85);
  const [avgShiftsPerSeat, setAvgShiftsPerSeat] = React.useState(2.2);
  const [avgFeePerShift, setAvgFeePerShift] = React.useState(700);
  const [rent, setRent] = React.useState(28000);
  const [electricityCost, setElectricityCost] = React.useState(14000);
  const [staffAndWifiCost, setStaffAndWifiCost] = React.useState(16000);

  const occupancySliderRef = React.useRef<HTMLInputElement>(null);

  React.useEffect(() => {
    const el = occupancySliderRef.current;
    if (!el) return;
    el.style.setProperty("--attr-min", el.min || "25");
    el.style.setProperty("--attr-max", el.max || "100");
    el.style.setProperty("--control-value", String(occupancyPct));
  }, [occupancyPct]);

  const activeSeatEquivalents = totalSeats * (occupancyPct / 100) * avgShiftsPerSeat;
  const monthlyRevenue = Math.round(activeSeatEquivalents * avgFeePerShift);
  const totalExpenses = Math.max(0, rent + electricityCost + staffAndWifiCost);
  const netProfit = monthlyRevenue - totalExpenses;
  const annualProfit = netProfit * 12;
  const marginPct = monthlyRevenue > 0 ? Math.round((netProfit / monthlyRevenue) * 100) : 0;

  const bracket = resolveBracketForSeatCount(totalSeats);
  const proMonthlyCost = bracket.pro.monthly;
  const feeLeakageSavedEstimate = Math.round(monthlyRevenue * 0.08);

  return (
    <div className="grid grid-cols-1 gap-8 lg:grid-cols-12">
      {/* Left Input Form */}
      <Card className="lg:col-span-7">
        <CardHeader className="flex flex-row items-center gap-2">
          <Calculator className="h-5 w-5 text-blue-600" aria-hidden="true" />
          <CardTitle className="text-lg">Enter Your Reading Room Numbers</CardTitle>
        </CardHeader>
        <CardContent className="space-y-5">
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <Label htmlFor="calc-seats">Total Reading Desks / Seats</Label>
              <Input
                id="calc-seats"
                type="number"
                min={10}
                max={1000}
                value={totalSeats}
                onChange={(e) => setTotalSeats(Math.max(0, Number(e.target.value) || 0))}
                onBlur={() => setTotalSeats((v) => Math.max(1, Math.min(1000, v || 1)))}
              />
            </div>
            <div>
              <Label htmlFor="calc-fee">Average Monthly Fee per Shift (INR)</Label>
              <Input
                id="calc-fee"
                type="number"
                min={100}
                max={10000}
                step={50}
                value={avgFeePerShift}
                onChange={(e) => setAvgFeePerShift(Math.max(0, Number(e.target.value) || 0))}
              />
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between">
              <Label htmlFor="calc-occ">Shift Occupancy Rate (%)</Label>
              <span className="text-sm font-bold text-blue-700">{occupancyPct}%</span>
            </div>
            <input
              ref={occupancySliderRef}
              id="calc-occ"
              type="range"
              min={25}
              max={100}
              step={1}
              value={occupancyPct}
              aria-valuetext={`${occupancyPct} percent occupancy`}
              onChange={(e) => setOccupancyPct(Number(e.target.value))}
              className="brand-slider"
            />
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <Label htmlFor="calc-shifts">Avg Shifts Stacked per Seat / Day</Label>
              <Input
                id="calc-shifts"
                type="number"
                min={1}
                max={4}
                step={0.1}
                value={avgShiftsPerSeat}
                onChange={(e) => setAvgShiftsPerSeat(Number(e.target.value) || 0)}
                onBlur={() => setAvgShiftsPerSeat((v) => Math.max(1, Math.min(4, v || 1)))}
              />
              <p className="mt-1 text-xs text-slate-500">
                Tip: Stacking Morning + Evening shifts pushes multiplier from 1.0x to 2.2x+.
              </p>
            </div>
            <div>
              <Label htmlFor="calc-rent">Monthly Hall Rent (INR)</Label>
              <Input
                id="calc-rent"
                type="number"
                min={0}
                step={500}
                value={rent}
                onChange={(e) => setRent(Math.max(0, Number(e.target.value) || 0))}
              />
            </div>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <Label htmlFor="calc-elec">Monthly AC &amp; Electricity Bill (INR)</Label>
              <Input
                id="calc-elec"
                type="number"
                min={0}
                step={500}
                value={electricityCost}
                onChange={(e) => setElectricityCost(Math.max(0, Number(e.target.value) || 0))}
              />
            </div>
            <div>
              <Label htmlFor="calc-staff">Staff, Wi-Fi, Water &amp; Cleaning (INR)</Label>
              <Input
                id="calc-staff"
                type="number"
                min={0}
                step={500}
                value={staffAndWifiCost}
                onChange={(e) => setStaffAndWifiCost(Math.max(0, Number(e.target.value) || 0))}
              />
            </div>
          </div>
        </CardContent>
      </Card>

      {/* Right Live Profit Breakdown */}
      <div className="space-y-5 lg:col-span-5">
        <Card className="border-2 border-blue-600 bg-slate-900 text-white">
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-lg text-white">
              <TrendingUp className="h-5 w-5 text-emerald-400" aria-hidden="true" />
              Projected Monthly Unit Economics
            </CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            <div>
              <p className="text-xs uppercase tracking-wider text-slate-400">Net Monthly Profit</p>
              <p
                className={`mt-1 text-4xl font-extrabold ${
                  netProfit >= 0 ? "text-emerald-400" : "text-red-400"
                }`}
              >
                {formatInr(netProfit)}
              </p>
              <p className="mt-1 text-xs text-slate-300">
                Profit Margin: <strong>{marginPct}%</strong> · Annual Net:{" "}
                <strong>{formatInr(annualProfit)}</strong>
              </p>
            </div>

            <div className="space-y-2 rounded-xl bg-slate-800/80 p-4 text-sm">
              <div className="flex items-center justify-between">
                <span className="text-slate-300">Active Shift Admissions</span>
                <span className="font-semibold">{Math.round(activeSeatEquivalents)} students</span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-slate-300">Gross Monthly Revenue</span>
                <span className="font-semibold text-white">{formatInr(monthlyRevenue)}</span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-slate-300">Total Monthly OpEx</span>
                <span className="font-semibold text-amber-300">-{formatInr(totalExpenses)}</span>
              </div>
              <div className="flex items-center justify-between border-t border-slate-700 pt-2">
                <span className="text-slate-300">LibManager Pro ({bracket.label})</span>
                <span className="font-semibold text-blue-300">₹{proMonthlyCost}/mo</span>
              </div>
            </div>

            <div className="rounded-xl bg-emerald-950/60 border border-emerald-700/60 p-3.5 text-xs text-emerald-100">
              Stopping ~8% manual register fee leakage &amp; unbilled overstays adds roughly{" "}
              <strong>{formatInr(feeLeakageSavedEstimate)}/month</strong> — over{" "}
              <strong>{Math.max(1, Math.round(feeLeakageSavedEstimate / proMonthlyCost))}x</strong> your SaaS subscription.
            </div>

            <Link
              href="/login"
              className="inline-flex min-h-11 w-full items-center justify-center rounded-xl bg-blue-600 px-5 py-3 text-sm font-semibold text-white hover:bg-blue-500"
            >
              Start 30-Day Free Pro Trial — Protect Your Margin
            </Link>
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
