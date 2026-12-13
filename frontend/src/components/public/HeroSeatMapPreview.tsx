"use client";

import * as React from "react";
import { Badge } from "@/components/ui/badge";

type ShiftPreviewKey = "MORNING" | "EVENING" | "FULL_DAY";

const SHIFT_PRESETS: Record<
  ShiftPreviewKey,
  {
    label: string;
    time: string;
    occupiedPct: number;
    seats: Array<{ code: string; status: "FREE" | "OCCUPIED" | "EXPIRING" | "FULL"; holder: string }>;
  }
> = {
  MORNING: {
    label: "Morning Shift",
    time: "06:00 – 14:00",
    occupiedPct: 83,
    seats: [
      { code: "S-1", status: "FULL", holder: "Aarav S. (Full Day)" },
      { code: "S-2", status: "OCCUPIED", holder: "Priya V. (Morning)" },
      { code: "S-3", status: "OCCUPIED", holder: "Rohit K. (Morning)" },
      { code: "S-4", status: "EXPIRING", holder: "Neha G. (Due in 2d)" },
      { code: "S-5", status: "FREE", holder: "Available for Morning" },
      { code: "S-6", status: "OCCUPIED", holder: "Ankit M. (Morning)" },
      { code: "S-7", status: "FULL", holder: "Vikram P. (Full Day)" },
      { code: "S-8", status: "OCCUPIED", holder: "Komal R. (Morning)" },
      { code: "S-9", status: "FREE", holder: "Available for Morning" },
      { code: "S-10", status: "OCCUPIED", holder: "Deepak T. (Morning)" },
      { code: "S-11", status: "EXPIRING", holder: "Sonal B. (Buffer)" },
      { code: "S-12", status: "OCCUPIED", holder: "Harsh D. (Morning)" },
    ],
  },
  EVENING: {
    label: "Evening Shift",
    time: "14:00 – 22:00",
    occupiedPct: 75,
    seats: [
      { code: "S-1", status: "FULL", holder: "Aarav S. (Full Day)" },
      { code: "S-2", status: "FREE", holder: "Free (Morning booked by Priya)" },
      { code: "S-3", status: "OCCUPIED", holder: "Manish Y. (Evening)" },
      { code: "S-4", status: "OCCUPIED", holder: "Ritu N. (Evening)" },
      { code: "S-5", status: "OCCUPIED", holder: "Tarun J. (Evening)" },
      { code: "S-6", status: "FREE", holder: "Free (Morning booked by Ankit)" },
      { code: "S-7", status: "FULL", holder: "Vikram P. (Full Day)" },
      { code: "S-8", status: "EXPIRING", holder: "Kavita S. (Due in 1d)" },
      { code: "S-9", status: "OCCUPIED", holder: "Nikhil C. (Evening)" },
      { code: "S-10", status: "FREE", holder: "Available for Evening" },
      { code: "S-11", status: "OCCUPIED", holder: "Aman L. (Evening)" },
      { code: "S-12", status: "OCCUPIED", holder: "Zoya A. (Evening)" },
    ],
  },
  FULL_DAY: {
    label: "24h / Full Day",
    time: "00:00 – 23:59",
    occupiedPct: 100,
    seats: [
      { code: "S-1", status: "FULL", holder: "Blocked: Aarav S." },
      { code: "S-2", status: "OCCUPIED", holder: "Blocked by Morning shift" },
      { code: "S-3", status: "OCCUPIED", holder: "Blocked by Morning + Evening" },
      { code: "S-4", status: "EXPIRING", holder: "Blocked by Neha G. + Ritu N." },
      { code: "S-5", status: "OCCUPIED", holder: "Blocked by Evening shift" },
      { code: "S-6", status: "OCCUPIED", holder: "Blocked by Morning shift" },
      { code: "S-7", status: "FULL", holder: "Blocked: Vikram P." },
      { code: "S-8", status: "OCCUPIED", holder: "Blocked by Morning + Evening" },
      { code: "S-9", status: "OCCUPIED", holder: "Blocked by Evening shift" },
      { code: "S-10", status: "OCCUPIED", holder: "Blocked by Morning shift" },
      { code: "S-11", status: "EXPIRING", holder: "Blocked by Sonal B. + Aman L." },
      { code: "S-12", status: "OCCUPIED", holder: "Blocked by Morning + Evening" },
    ],
  },
};

export function HeroSeatMapPreview() {
  const [shift, setShift] = React.useState<ShiftPreviewKey>("MORNING");
  const [selectedCode, setSelectedCode] = React.useState("S-2");

  const preset = SHIFT_PRESETS[shift];
  const inspected =
    preset.seats.find((s) => s.code === selectedCode) ?? preset.seats[0]!;

  return (
    <div className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xl">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-3">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wide text-blue-600">
            Interactive Seat-Clash Engine Preview
          </p>
          <p className="text-sm font-bold text-slate-900">
            First Floor AC Hall · {preset.time}
          </p>
        </div>
        <Badge variant="success">{preset.occupiedPct}% Shift Utilized</Badge>
      </div>

      {/* Shift Switcher */}
      <div className="mt-3 flex flex-wrap gap-1.5" role="group" aria-label="Preview shifts">
        {(Object.keys(SHIFT_PRESETS) as ShiftPreviewKey[]).map((key) => (
          <button
            key={key}
            type="button"
            onClick={() => setShift(key)}
            aria-pressed={shift === key}
            className={`min-h-9 rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors cursor-pointer ${
              shift === key
                ? "bg-slate-900 text-white"
                : "bg-slate-100 text-slate-700 hover:bg-slate-200"
            }`}
          >
            {SHIFT_PRESETS[key].label}
          </button>
        ))}
      </div>

      {/* Interactive Tile Matrix */}
      <div className="mt-4 grid grid-cols-4 gap-2 sm:grid-cols-6">
        {preset.seats.map((seat) => {
          const isSelected = seat.code === selectedCode;
          const colorCls =
            seat.status === "FREE"
              ? "border-emerald-300 bg-emerald-50 text-emerald-900"
              : seat.status === "EXPIRING"
                ? "border-amber-300 bg-amber-50 text-amber-900"
                : seat.status === "FULL"
                  ? "border-slate-700 bg-slate-800 text-white"
                  : "border-blue-300 bg-blue-50 text-blue-900";

          return (
            <button
              key={seat.code}
              type="button"
              onClick={() => setSelectedCode(seat.code)}
              aria-pressed={isSelected}
              className={`min-h-12 rounded-lg border px-2 py-2 text-center text-xs font-bold transition-transform cursor-pointer ${colorCls} ${
                isSelected ? "ring-2 ring-blue-600 ring-offset-1" : ""
              }`}
            >
              {seat.code}
            </button>
          );
        })}
      </div>

      {/* Selected Seat Status Strip */}
      <div
        aria-live="polite"
        className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-50 px-3.5 py-2.5 text-xs"
      >
        <span className="font-semibold text-slate-900">
          Desk {inspected.code}: <span className="font-normal text-slate-700">{inspected.holder}</span>
        </span>
        <span className="font-medium text-emerald-700">GiST Clash Check: Verified</span>
      </div>
    </div>
  );
}
