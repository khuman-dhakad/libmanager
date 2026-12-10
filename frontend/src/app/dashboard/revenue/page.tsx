"use client";

import * as React from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  PieChart,
  Pie,
  Cell,
} from "recharts";
import { Lock, Search } from "lucide-react";
import { apiFetch, ApiError } from "@/lib/api";
import type { MonthlyRevenueSummary, PaymentMode } from "@/lib/types";
import { formatDateShort, formatInr, todayIsoDate } from "@/lib/utils";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/form-controls";
import { QueryErrorState } from "@/components/ui/query-error-state";

const MODES: PaymentMode[] = ["UPI", "CASH", "BANK_TRANSFER", "CARD"];
const PIE_COLORS = ["#2563eb", "#059669", "#7c3aed", "#f59e0b"];

export default function RevenuePage() {
  const [month, setMonth] = React.useState(todayIsoDate().slice(0, 7));
  const [search, setSearch] = React.useState("");
  const [debouncedSearch, setDebouncedSearch] = React.useState("");

  React.useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedSearch(search.trim()), 250);
    return () => window.clearTimeout(timer);
  }, [search]);

  const revenueQuery = useQuery({
    queryKey: ["revenue", month, debouncedSearch],
    queryFn: () => {
      const params = new URLSearchParams({ month });
      if (debouncedSearch) params.set("search", debouncedSearch);
      return apiFetch<MonthlyRevenueSummary>(`/api/v1/revenue/summary?${params.toString()}`);
    },
    retry: (count, err) => !(err instanceof ApiError && err.status === 403) && count < 1,
  });

  const isLocked = revenueQuery.error instanceof ApiError && revenueQuery.error.status === 403;
  const data = revenueQuery.data;

  const pieData = React.useMemo(() => {
    if (!data) return [];
    return MODES.map((m) => ({
      name: m,
      value: Number(data.paymentSourceBreakdown?.[m] ?? 0),
    })).filter((x) => x.value > 0);
  }, [data]);

  const weeklyData = React.useMemo(
    () =>
      (data?.weeklyRevenueSeries ?? []).map((w) => ({
        week: `Week ${w.weekNumber}`,
        revenue: Number(w.revenue ?? 0),
      })),
    [data?.weeklyRevenueSeries]
  );

  if (isLocked) {
    if (revenueQuery.isError && !isLocked) {
    return (
      <QueryErrorState
        error={revenueQuery.error}
        onRetry={() => {
          void revenueQuery.refetch();
        }}
      />
    );
  }

  return (
      <div className="space-y-6">
        <div>
          <h1 className="text-xl font-bold text-slate-900">Revenue Analytics</h1>
          <p className="text-sm text-slate-500">Monthly UPI vs Cash collection &amp; weekly fee breakdown</p>
        </div>
        <Card className="border-amber-200 bg-amber-50/50">
          <CardContent className="flex flex-col items-start gap-4 py-8 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3">
              <div className="rounded-xl bg-amber-100 p-3 text-amber-800">
                <Lock className="h-5 w-5" />
              </div>
              <div>
                <h2 className="text-base font-semibold text-slate-900">
                  Financial Revenue Reports require Mini or Pro Plan
                </h2>
                <p className="mt-1 text-sm text-slate-600">
                  Upgrade your plan in Settings to access monthly revenue breakdowns, weekly fee charts,
                  and searchable receipt ledgers.
                </p>
              </div>
            </div>
            <Link
              href="/dashboard/settings"
              className="inline-flex min-h-11 shrink-0 items-center rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
            >
              View Upgrade Plans
            </Link>
          </CardContent>
        </Card>
      </div>
    );
  }

  if (revenueQuery.isError && !isLocked) {
    return (
      <QueryErrorState
        error={revenueQuery.error}
        onRetry={() => {
          void revenueQuery.refetch();
        }}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-slate-900">Revenue Analytics</h1>
          <p className="text-sm text-slate-500">
            Track monthly student collections, payment modes, and due clearances
          </p>
        </div>
        <div className="flex items-center gap-2">
          <label htmlFor="revenue-month" className="visually-hidden">
            Select Month
          </label>
          <Input
            id="revenue-month"
            type="month"
            value={month}
            onChange={(e) => setMonth(e.target.value)}
            className="w-44"
          />
        </div>
      </div>

      {/* 3 Revenue Summary Cards */}
      <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
        <Card>
          <CardHeader>
            <CardTitle className="text-sm font-medium text-slate-500">Current Month Revenue</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-3xl font-bold text-slate-900">{formatInr(data?.totalRevenue ?? 0)}</p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-sm font-medium text-slate-500">UPI Payment</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-3xl font-bold text-blue-700">{formatInr(data?.upiPayment ?? 0)}</p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-sm font-medium text-slate-500">Cash Payment</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-3xl font-bold text-emerald-700">{formatInr(data?.cashPayment ?? 0)}</p>
          </CardContent>
        </Card>
      </div>

      {/* Charts */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Payment Source Breakdown</CardTitle>
          </CardHeader>
          <CardContent>
            {pieData.length > 0 ? (
              <div className="grid grid-cols-1 items-center gap-4 sm:grid-cols-2">
                <div className="h-56">
                  <ResponsiveContainer width="100%" height="100%">
                    <PieChart>
                      <Pie
                        data={pieData}
                        dataKey="value"
                        nameKey="name"
                        cx="50%"
                        cy="50%"
                        innerRadius={48}
                        outerRadius={78}
                        paddingAngle={3}
                      >
                        {pieData.map((entry, idx) => (
                          <Cell key={entry.name} fill={PIE_COLORS[idx % PIE_COLORS.length]} />
                        ))}
                      </Pie>
                      <Tooltip formatter={(val: unknown) => [formatInr(Number(val ?? 0)), "Total"]} />
                    </PieChart>
                  </ResponsiveContainer>
                </div>
                <div className="space-y-2 text-sm">
                  {pieData.map((entry, idx) => (
                    <div key={entry.name} className="flex items-center justify-between">
                      <span className="flex items-center gap-2 text-slate-600">
                        <span
                          className="inline-block h-3 w-3 rounded-full"
                          style={{ backgroundColor: PIE_COLORS[idx % PIE_COLORS.length] }}
                        />
                        {entry.name}
                      </span>
                      <span className="font-semibold text-slate-900">{formatInr(entry.value)}</span>
                    </div>
                  ))}
                </div>
              </div>
            ) : (
              <div className="flex h-56 items-center justify-center text-sm text-slate-400">
                No transactions in {month}.
              </div>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Weekly Revenue Trends</CardTitle>
          </CardHeader>
          <CardContent className="h-60">
            {weeklyData.length > 0 ? (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={weeklyData}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="week" fontSize={12} />
                  <YAxis fontSize={12} />
                  <Tooltip formatter={(val: unknown) => [formatInr(Number(val ?? 0)), "Revenue"]} />
                  <Bar dataKey="revenue" fill="#2563eb" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            ) : (
              <div className="flex h-full items-center justify-center text-sm text-slate-400">
                No weekly data for {month}.
              </div>
            )}
          </CardContent>
        </Card>
      </div>

      {/* All Transactions Table */}
      <Card>
        <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <CardTitle>All Transactions</CardTitle>
          <div className="relative w-full sm:w-72">
            <Search className="pointer-events-none absolute left-3 top-3.5 h-4 w-4 text-slate-400" />
            <label htmlFor="rev-search" className="visually-hidden">
              Search transactions
            </label>
            <Input
              id="rev-search"
              placeholder="Search receipt # or student..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              className="pl-9"
            />
          </div>
        </CardHeader>
        <CardContent className="p-0">
          <div
            className="table-wrapper"
            role="region"
            tabIndex={0}
            aria-label="Revenue transactions ledger"
          >
            <table className="w-full border-collapse text-left text-sm">
              <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500">
                <tr>
                  <th scope="col" className="px-4 py-3 font-semibold">Receipt #</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Student</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Type</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Mode</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Date</th>
                  <th scope="col" className="px-4 py-3 font-semibold text-right">Paid</th>
                  <th scope="col" className="px-4 py-3 font-semibold text-right">Due</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data?.transactions?.length ? (
                  data.transactions.map((tx) => (
                    <tr key={tx.paymentId} className="hover:bg-slate-50">
                      <td className="whitespace-nowrap px-4 py-3 font-mono text-xs text-slate-700">
                        {tx.receiptNumber}
                      </td>
                      <td className="px-4 py-3">
                        <span className="font-medium text-slate-900">{tx.studentName}</span>
                        <span className="block font-mono text-xs text-slate-500">{tx.memberCode}</span>
                      </td>
                      <td className="px-4 py-3">
                        <Badge variant="info">{tx.transactionType.replace("_", " ")}</Badge>
                      </td>
                      <td className="px-4 py-3 text-slate-600">{tx.paymentMode}</td>
                      <td className="whitespace-nowrap px-4 py-3 text-slate-600">
                        {formatDateShort(tx.paymentDate)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-right font-semibold text-emerald-700">
                        {formatInr(tx.amountPaid)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-right font-medium text-amber-700">
                        {tx.feeDue > 0 ? formatInr(tx.feeDue) : "-"}
                      </td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={7} className="px-4 py-10 text-center text-slate-400">
                      No transactions found.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </CardContent>
      </Card>
    </div>
  );
}
