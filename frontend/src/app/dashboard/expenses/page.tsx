"use client";

import * as React from "react";
import Link from "next/link";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  PieChart,
  Pie,
  Cell,
} from "recharts";
import { Plus, Pencil, Trash2, Lock } from "lucide-react";
import { apiFetch, ApiError } from "@/lib/api";
import type { ExpenseAnalytics, ExpenseCategory, PaymentMode } from "@/lib/types";
import { formatDateShort, formatInr, todayIsoDate } from "@/lib/utils";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input, Label, Select, Textarea } from "@/components/ui/form-controls";
import { NativeDialog } from "@/components/ui/dialog";
import { QueryErrorState } from "@/components/ui/query-error-state";
import { useToast } from "@/components/ui/toast";

const EXPENSE_CATEGORIES: ExpenseCategory[] = [
  "RENT",
  "ELECTRICITY_AC",
  "WIFI",
  "SALARY",
  "MAINTENANCE",
  "WATER",
  "OTHER",
];

const PAYMENT_MODES: PaymentMode[] = ["CASH", "UPI", "BANK_TRANSFER", "CARD"];
const PIE_COLORS = ["#2563eb", "#059669", "#7c3aed", "#d97706"];

interface ExpenseItem {
  id: string;
  title: string;
  category: ExpenseCategory;
  amount: number;
  paymentMode: PaymentMode;
  expenseDate: string;
  notes: string | null;
}

export default function ExpensesPage() {
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [month, setMonth] = React.useState(todayIsoDate().slice(0, 7));
  const [activeTab, setActiveTab] = React.useState<"analytics" | "transactions">("analytics");
  const [dialogOpen, setDialogOpen] = React.useState(false);
  const [editing, setEditing] = React.useState<ExpenseItem | null>(null);

  const [title, setTitle] = React.useState("");
  const [category, setCategory] = React.useState<ExpenseCategory>("ELECTRICITY_AC");
  const [amount, setAmount] = React.useState("");
  const [paymentMode, setPaymentMode] = React.useState<PaymentMode>("UPI");
  const [expenseDate, setExpenseDate] = React.useState(todayIsoDate());
  const [notes, setNotes] = React.useState("");
  const [saving, setSaving] = React.useState(false);
  const [errorMsg, setErrorMsg] = React.useState<string | null>(null);

  const expensesQuery = useQuery({
    queryKey: ["expenses", month],
    queryFn: () => apiFetch<ExpenseAnalytics>(`/api/v1/expenses?month=${month}`),
    retry: (count, err) => !(err instanceof ApiError && err.status === 403) && count < 1,
  });

  const openCreate = () => {
    setEditing(null);
    setTitle("");
    setCategory("ELECTRICITY_AC");
    setAmount("");
    setPaymentMode("UPI");
    setExpenseDate(todayIsoDate());
    setNotes("");
    setErrorMsg(null);
    setDialogOpen(true);
  };

  const openEdit = (item: ExpenseItem) => {
    setEditing(item);
    setTitle(item.title);
    setCategory(item.category);
    setAmount(String(item.amount));
    setPaymentMode(item.paymentMode);
    setExpenseDate(item.expenseDate);
    setNotes(item.notes ?? "");
    setErrorMsg(null);
    setDialogOpen(true);
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmedTitle = title.trim();
    const parsedAmount = Number(amount);
    if (!trimmedTitle) {
      setErrorMsg("Expense title is required.");
      return;
    }
    if (!Number.isFinite(parsedAmount) || parsedAmount <= 0) {
      setErrorMsg("Enter a valid expense amount greater than 0.");
      return;
    }
    setSaving(true);
    setErrorMsg(null);
    try {
      const payload = {
        title: trimmedTitle,
        category,
        amount: parsedAmount,
        paymentMode,
        expenseDate,
        notes: notes.trim() || null,
      };
      if (editing) {
        await apiFetch(`/api/v1/expenses/${editing.id}`, {
          method: "PUT",
          body: JSON.stringify(payload),
        });
        notify("Expense updated");
      } else {
        await apiFetch("/api/v1/expenses", {
          method: "POST",
          body: JSON.stringify(payload),
        });
        notify("Expense recorded");
      }
      await queryClient.invalidateQueries({ queryKey: ["expenses"] });
      setDialogOpen(false);
    } catch (err) {
      setErrorMsg(err instanceof ApiError ? err.detail : "Failed to save expense");
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (id: string) => {
    if (typeof window !== "undefined" && !window.confirm("Delete this expense entry?")) {
      return;
    }
    try {
      await apiFetch(`/api/v1/expenses/${id}`, { method: "DELETE" });
      notify("Expense deleted");
      await queryClient.invalidateQueries({ queryKey: ["expenses"] });
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Unable to delete expense", "error");
    }
  };

  const isFeatureLocked =
    expensesQuery.error instanceof ApiError && expensesQuery.error.status === 403;

  const data = expensesQuery.data;
  const breakdownData = React.useMemo(() => {
    if (!data) return [];
    return PAYMENT_MODES.map((mode) => ({
      name: mode,
      value: Number(data.paymentBreakdown?.[mode] ?? 0),
    })).filter((entry) => entry.value > 0);
  }, [data]);

  if (isFeatureLocked) {
    return (
      <div className="space-y-6">
        <div className="flex items-center justify-between">
          <div>
            <h1 className="text-xl font-bold text-slate-900">Expenses</h1>
            <p className="text-sm text-slate-500">Track rent, electricity, Wi-Fi, salaries & maintenance</p>
          </div>
        </div>
        <Card className="border-amber-200 bg-amber-50/50">
          <CardContent className="flex flex-col items-start gap-4 py-8 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3">
              <div className="rounded-xl bg-amber-100 p-3 text-amber-800">
                <Lock className="h-5 w-5" />
              </div>
              <div>
                <h2 className="text-base font-semibold text-slate-900">
                  Expense Tracker requires Mini or Pro Plan
                </h2>
                <p className="mt-1 text-sm text-slate-600">
                  {expensesQuery.error instanceof ApiError
                    ? expensesQuery.error.detail
                    : "Upgrade to unlock full expense analytics, CSV/PDF reports, and profit tracking."}
                </p>
              </div>
            </div>
            <Link
              href="/dashboard/settings"
              className="inline-flex min-h-11 shrink-0 items-center rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
            >
              Upgrade Plan
            </Link>
          </CardContent>
        </Card>
      </div>
    );
  }

  if (expensesQuery.isError && !isFeatureLocked) {
    return (
      <QueryErrorState
        error={expensesQuery.error}
        onRetry={() => {
          void expensesQuery.refetch();
        }}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-slate-900">Expense Management</h1>
          <p className="text-sm text-slate-500">Monitor branch operating costs by category &amp; payment mode</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <label htmlFor="expense-month" className="visually-hidden">
            Select Month
          </label>
          <Input
            id="expense-month"
            type="month"
            value={month}
            onChange={(e) => setMonth(e.target.value)}
            className="w-44"
          />
          <Button variant="primary" onClick={openCreate}>
            <Plus className="h-4 w-4" />
            Add Expense
          </Button>
        </div>
      </div>

      {/* 4 KPI Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Card>
          <CardHeader>
            <CardTitle className="text-sm font-medium text-slate-500">This Month Expense</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold text-slate-900">
              {formatInr(data?.thisMonthExpense ?? 0)}
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-sm font-medium text-slate-500">Total Expenses (All Time)</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold text-slate-900">
              {formatInr(data?.totalExpenses ?? 0)}
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-sm font-medium text-slate-500">Transaction Count</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold text-slate-900">{data?.transactionCount ?? 0}</p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-sm font-medium text-slate-500">Top Category</CardTitle>
          </CardHeader>
          <CardContent>
            <Badge variant="info" className="text-sm px-3 py-1">
              {data?.topCategory ? data.topCategory.replace("_", " ") : "None"}
            </Badge>
          </CardContent>
        </Card>
      </div>

      {/* View Switcher Tabs */}
      <div className="flex gap-2 border-b border-slate-200 pb-2" role="tablist" aria-label="Expense views">
        <Button
          role="tab"
          aria-selected={activeTab === "analytics"}
          variant={activeTab === "analytics" ? "primary" : "ghost"}
          onClick={() => setActiveTab("analytics")}
        >
          Analytics
        </Button>
        <Button
          role="tab"
          aria-selected={activeTab === "transactions"}
          variant={activeTab === "transactions" ? "primary" : "ghost"}
          onClick={() => setActiveTab("transactions")}
        >
          Transactions ({data?.items.length ?? 0})
        </Button>
      </div>

      {activeTab === "analytics" ? (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
          <Card className="lg:col-span-2">
            <CardHeader>
              <CardTitle>Monthly Expense Trend</CardTitle>
            </CardHeader>
            <CardContent className="h-72">
              {data?.expenseTrend?.length ? (
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart data={data.expenseTrend}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                    <XAxis dataKey="month" fontSize={12} />
                    <YAxis fontSize={12} />
                    <Tooltip
                      formatter={(val: unknown) => [formatInr(Number(val ?? 0)), "Expense"]}
                    />
                    <Area
                      type="monotone"
                      dataKey="total"
                      stroke="#2563eb"
                      fill="#dbeafe"
                      strokeWidth={2}
                    />
                  </AreaChart>
                </ResponsiveContainer>
              ) : (
                <div className="flex h-full items-center justify-center text-sm text-slate-400">
                  No expense trend data yet for this branch.
                </div>
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Payment Mode Breakdown</CardTitle>
            </CardHeader>
            <CardContent>
              {breakdownData.length > 0 ? (
                <>
                  <div className="h-52">
                    <ResponsiveContainer width="100%" height="100%">
                      <PieChart>
                        <Pie
                          data={breakdownData}
                          dataKey="value"
                          nameKey="name"
                          cx="50%"
                          cy="50%"
                          innerRadius={52}
                          outerRadius={80}
                          paddingAngle={3}
                        >
                          {breakdownData.map((entry, idx) => (
                            <Cell key={entry.name} fill={PIE_COLORS[idx % PIE_COLORS.length]} />
                          ))}
                        </Pie>
                        <Tooltip
                          formatter={(val: unknown) => [formatInr(Number(val ?? 0)), "Amount"]}
                        />
                      </PieChart>
                    </ResponsiveContainer>
                  </div>
                  <div className="mt-2 space-y-1.5 text-sm">
                    {breakdownData.map((entry, idx) => (
                      <div key={entry.name} className="flex items-center justify-between">
                        <span className="flex items-center gap-2 text-slate-600">
                          <span
                            className="inline-block h-2.5 w-2.5 rounded-full"
                            style={{ backgroundColor: PIE_COLORS[idx % PIE_COLORS.length] }}
                          />
                          {entry.name}
                        </span>
                        <span className="font-semibold text-slate-900">{formatInr(entry.value)}</span>
                      </div>
                    ))}
                  </div>
                </>
              ) : (
                <div className="flex h-52 items-center justify-center text-sm text-slate-400">
                  No expenses logged in {month}.
                </div>
              )}
            </CardContent>
          </Card>
        </div>
      ) : (
        <Card>
          <CardContent className="p-0">
            <div
              className="table-wrapper"
              role="region"
              tabIndex={0}
              aria-label="Expense transactions table"
            >
              <table className="w-full border-collapse text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500">
                  <tr>
                    <th scope="col" className="px-4 py-3 font-semibold">Date</th>
                    <th scope="col" className="px-4 py-3 font-semibold">Title</th>
                    <th scope="col" className="px-4 py-3 font-semibold">Category</th>
                    <th scope="col" className="px-4 py-3 font-semibold">Mode</th>
                    <th scope="col" className="px-4 py-3 font-semibold text-right">Amount</th>
                    <th scope="col" className="px-4 py-3 font-semibold text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {data?.items.length ? (
                    data.items.map((item) => (
                      <tr key={item.id} className="hover:bg-slate-50">
                        <td className="whitespace-nowrap px-4 py-3 text-slate-600">
                          {formatDateShort(item.expenseDate)}
                        </td>
                        <td className="px-4 py-3">
                          <p className="font-medium text-slate-900">{item.title}</p>
                          {item.notes ? (
                            <p className="text-xs text-slate-500">{item.notes}</p>
                          ) : null}
                        </td>
                        <td className="px-4 py-3">
                          <Badge>{item.category.replace("_", " ")}</Badge>
                        </td>
                        <td className="px-4 py-3 text-slate-600">{item.paymentMode}</td>
                        <td className="whitespace-nowrap px-4 py-3 text-right font-semibold text-slate-900">
                          {formatInr(item.amount)}
                        </td>
                        <td className="whitespace-nowrap px-4 py-3 text-right">
                          <div className="inline-flex items-center gap-1">
                            <Button
                              variant="ghost"
                              size="icon"
                              aria-label={`Edit ${item.title}`}
                              onClick={() => openEdit(item)}
                            >
                              <Pencil className="h-4 w-4" />
                            </Button>
                            <Button
                              variant="ghost"
                              size="icon"
                              aria-label={`Delete ${item.title}`}
                              onClick={() => handleDelete(item.id)}
                            >
                              <Trash2 className="h-4 w-4 text-red-600" />
                            </Button>
                          </div>
                        </td>
                      </tr>
                    ))
                  ) : (
                    <tr>
                      <td colSpan={6} className="px-4 py-10 text-center text-slate-400">
                        No expenses recorded for {month}.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </CardContent>
        </Card>
      )}

      <NativeDialog
        open={dialogOpen}
        onClose={() => setDialogOpen(false)}
        title={editing ? "Edit Expense" : "Add Expense"}
        size="md"
      >
        <form onSubmit={handleSave} className="space-y-4">
          <div>
            <Label htmlFor="exp-title">Expense Title</Label>
            <Input
              id="exp-title"
              required
              placeholder="e.g., Electricity Bill - November"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
            />
          </div>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <Label htmlFor="exp-cat">Category</Label>
              <Select
                id="exp-cat"
                value={category}
                onChange={(e) => setCategory(e.target.value as ExpenseCategory)}
              >
                {EXPENSE_CATEGORIES.map((c) => (
                  <option key={c} value={c}>
                    {c.replace("_", " ")}
                  </option>
                ))}
              </Select>
            </div>
            <div>
              <Label htmlFor="exp-mode">Payment Mode</Label>
              <Select
                id="exp-mode"
                value={paymentMode}
                onChange={(e) => setPaymentMode(e.target.value as PaymentMode)}
              >
                {PAYMENT_MODES.map((m) => (
                  <option key={m} value={m}>
                    {m}
                  </option>
                ))}
              </Select>
            </div>
          </div>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <Label htmlFor="exp-amount">Amount (INR)</Label>
              <Input
                id="exp-amount"
                type="number"
                min={0.01}
                step="0.01"
                required
                value={amount}
                onChange={(e) => setAmount(e.target.value)}
              />
            </div>
            <div>
              <Label htmlFor="exp-date">Expense Date</Label>
              <Input
                id="exp-date"
                type="date"
                required
                value={expenseDate}
                onChange={(e) => setExpenseDate(e.target.value)}
              />
            </div>
          </div>
          <div>
            <Label htmlFor="exp-notes">Notes (Optional)</Label>
            <Textarea
              id="exp-notes"
              placeholder="Vendor name or bill reference..."
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
            />
          </div>
          {errorMsg ? (
            <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{errorMsg}</p>
          ) : null}
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="outline" onClick={() => setDialogOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" variant="primary" disabled={saving}>
              {saving ? "Saving..." : editing ? "Update Expense" : "Save Expense"}
            </Button>
          </div>
        </form>
      </NativeDialog>
    </div>
  );
}
