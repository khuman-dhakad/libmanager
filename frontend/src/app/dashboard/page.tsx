"use client";

import * as React from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { ArrowDownRight, ArrowUpRight, Check, Send, Users, X } from "lucide-react";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { QueryErrorState } from "@/components/ui/query-error-state";
import { NativeDialog } from "@/components/ui/dialog";
import { Input, Label, Select } from "@/components/ui/form-controls";
import { CollectDueModal } from "@/components/modals/CollectDueModal";
import { RenewSubscriptionModal } from "@/components/modals/RenewSubscriptionModal";
import { useToast } from "@/components/ui/toast";
import { apiFetch, ApiError } from "@/lib/api";
import type {
  CursorPage,
  DashboardOverview,
  PaymentMode,
  SeatDescriptor,
  Shift,
  StudentStatus,
  StudentSummaryItem,
} from "@/lib/types";
import { addDaysIsoDate, formatDateShort, formatInr, todayIsoDate } from "@/lib/utils";

type ExpiryTabKey = "1_TO_3" | "4_TO_5" | "BUFFER" | "EXPIRED";

export default function DashboardOverviewPage() {
  const tDash = useTranslations("dashboard");
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [expiryTab, setExpiryTab] = React.useState<ExpiryTabKey>("1_TO_3");
  const [dueModalTarget, setDueModalTarget] = React.useState<{
    studentId: string;
    name: string;
    amount: number;
  } | null>(null);
  const [renewTarget, setRenewTarget] = React.useState<{
    studentId: string;
    name: string;
    endDate: string | null;
  } | null>(null);
  const [approveTarget, setApproveTarget] = React.useState<{
    studentId: string;
    name: string;
  } | null>(null);

  // Approve QR Modal state
  const [approveSeatId, setApproveSeatId] = React.useState("");
  const [approveShiftIds, setApproveShiftIds] = React.useState<string[]>([]);
  const [approveStart, setApproveStart] = React.useState(todayIsoDate);
  const [approveEnd, setApproveEnd] = React.useState(() => addDaysIsoDate(todayIsoDate(), 30));
  const [approveFee, setApproveFee] = React.useState("1000");
  const [approvePaid, setApprovePaid] = React.useState("1000");
  const [approveMode, setApproveMode] = React.useState<PaymentMode>("UPI");

  const overviewQuery = useQuery({
    queryKey: ["dashboard-overview"],
    queryFn: () => apiFetch<DashboardOverview>("/api/v1/dashboard/overview"),
  });

  const statusForTab: Record<ExpiryTabKey, StudentStatus> = {
    "1_TO_3": "EXPIRING_SOON",
    "4_TO_5": "EXPIRING_SOON",
    BUFFER: "BUFFER",
    EXPIRED: "EXPIRED",
  };

  const expiryStudentsQuery = useQuery({
    queryKey: ["upcoming-expiry-list", expiryTab],
    queryFn: () =>
      apiFetch<CursorPage<StudentSummaryItem>>(
        `/api/v1/students?status=${statusForTab[expiryTab]}&limit=50`
      ),
  });

  const shiftsQuery = useQuery({
    queryKey: ["settings-shifts"],
    queryFn: () => apiFetch<Shift[]>("/api/v1/settings/shifts"),
    enabled: Boolean(approveTarget),
  });

  React.useEffect(() => {
    if (!approveTarget) return;
    const today = todayIsoDate();
    setApproveStart(today);
    setApproveEnd(addDaysIsoDate(today, 30));
    setApproveSeatId("");
    setApproveShiftIds([]);
    setApproveMode("UPI");
  }, [approveTarget]);

  React.useEffect(() => {
    if (approveTarget && shiftsQuery.data && approveShiftIds.length === 0) {
      const firstActive = shiftsQuery.data.find((s) => s.active);
      if (firstActive) {
        setApproveShiftIds([firstActive.id]);
        setApproveFee(String(firstActive.defaultFee));
        setApprovePaid(String(firstActive.defaultFee));
      }
    }
  }, [approveTarget, shiftsQuery.data, approveShiftIds.length]);

  const availableSeatsQuery = useQuery({
    queryKey: ["approve-seats", approveStart, approveEnd, approveShiftIds.join(",")],
    queryFn: () => {
      const p = new URLSearchParams({ startDate: approveStart, endDate: approveEnd });
      approveShiftIds.forEach((id) => p.append("shiftIds", id));
      return apiFetch<SeatDescriptor[]>(`/api/v1/seats/available?${p.toString()}`);
    },
    enabled: Boolean(approveTarget) && approveShiftIds.length > 0,
  });

  const rejectMutation = useMutation({
    mutationFn: (studentId: string) =>
      apiFetch(`/api/v1/students/${studentId}/reject`, {
        method: "POST",
        body: JSON.stringify({ reason: "Rejected from Dashboard" }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["dashboard-overview"] });
      notify("QR registration rejected.");
    },
    onError: (err) => {
      notify(err instanceof ApiError ? err.detail : "Unable to reject registration", "error");
    },
  });

  const approveMutation = useMutation({
    mutationFn: () =>
      apiFetch(`/api/v1/students/${approveTarget?.studentId}/approve`, {
        method: "POST",
        body: JSON.stringify({
          enrollmentType: "FIXED",
          seatId: approveSeatId,
          shiftIds: approveShiftIds,
          startDate: approveStart,
          endDate: approveEnd,
          totalFee: Number(approveFee),
          amountPaid: Number(approvePaid),
          paymentMode: approveMode,
          sendWhatsAppReceipt: true,
          languageCode: "en",
        }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["dashboard-overview"] });
      queryClient.invalidateQueries({ queryKey: ["students"] });
      setApproveTarget(null);
      notify("Student approved and seat assigned.");
    },
    onError: (err) => {
      notify(err instanceof ApiError ? err.detail : "Approval failed", "error");
    },
  });

  const sendReminderMutation = useMutation({
    mutationFn: (studentId: string) =>
      apiFetch<{ dispatched: boolean; message?: string }>("/api/v1/messages/whatsapp-expiry", {
        method: "POST",
        body: JSON.stringify({
          studentId,
          templateCategory: "UTILITY_EXPIRY",
          languageCode: "en",
        }),
      }),
    onSuccess: (res) => {
      if (!res.dispatched) {
        notify(res.message || "WhatsApp reminder blocked.", "error");
        return;
      }
      notify("WhatsApp expiry reminder dispatched.");
    },
    onError: (err) => notify(err instanceof ApiError ? err.detail : "Unable to dispatch reminder", "error"),
  });

  const data = overviewQuery.data;

  const filteredExpiryItems = React.useMemo(() => {
    const items = expiryStudentsQuery.data?.items ?? [];
    if (expiryTab !== "1_TO_3" && expiryTab !== "4_TO_5") return items;
    const today = new Date(todayIsoDate() + "T00:00:00Z").getTime();
    return items.filter((st) => {
      if (!st.endDate) return false;
      const diffDays = Math.round(
        (new Date(st.endDate + "T00:00:00Z").getTime() - today) / (1000 * 60 * 60 * 24)
      );
      return expiryTab === "1_TO_3" ? diffDays >= 0 && diffDays <= 3 : diffDays >= 4 && diffDays <= 5;
    });
  }, [expiryStudentsQuery.data, expiryTab]);

  if (overviewQuery.isLoading) {
    return <p className="text-sm text-slate-500">Loading dashboard overview...</p>;
  }
  if (overviewQuery.isError) {
    return (
      <QueryErrorState
        error={overviewQuery.error}
        onRetry={() => {
          void overviewQuery.refetch();
        }}
      />
    );
  }

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold tracking-tight text-slate-900">Library Overview</h1>

      {/* 4 Primary KPI Cards */}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Card>
          <CardHeader>
            <CardTitle className="text-xs font-medium uppercase tracking-wide text-slate-500">
              {tDash("totalStudents")}
            </CardTitle>
          </CardHeader>
          <CardContent className="flex items-center justify-between">
            <span className="text-3xl font-bold text-slate-900">{data?.totalStudents ?? 0}</span>
            <Users className="h-6 w-6 text-slate-400" />
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-xs font-medium uppercase tracking-wide text-slate-500">
              {tDash("activeStudents")}
            </CardTitle>
          </CardHeader>
          <CardContent>
            <span className="text-3xl font-bold text-emerald-700">{data?.activeStudents ?? 0}</span>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-xs font-medium uppercase tracking-wide text-slate-500">
              {tDash("fullDayBooked")}
            </CardTitle>
          </CardHeader>
          <CardContent>
            <span className="text-3xl font-bold text-blue-700">{data?.fullDayBookedSeats ?? 0}</span>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-xs font-medium uppercase tracking-wide text-slate-500">
              {tDash("totalSeats")}
            </CardTitle>
          </CardHeader>
          <CardContent>
            <span className="text-3xl font-bold text-slate-900">{data?.totalSeats ?? 0}</span>
          </CardContent>
        </Card>
      </div>

      {/* Today's Stats + Payment Due + Pending QR Requests */}
      <div className="grid gap-4 lg:grid-cols-3">
        <Card>
          <CardHeader>
            <CardTitle>{tDash("todayStats")}</CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="flex items-center justify-between rounded-lg bg-slate-50 p-3">
              <div>
                <p className="text-xs text-slate-500">{tDash("attendanceMarked")}</p>
                <p className="text-2xl font-bold text-slate-900">{data?.todayAttendanceCount ?? 0}</p>
              </div>
              <Badge variant={(data?.attendanceDeltaVsYesterday ?? 0) >= 0 ? "success" : "warning"}>
                {(data?.attendanceDeltaVsYesterday ?? 0) >= 0 ? (
                  <ArrowUpRight className="mr-1 h-3 w-3" />
                ) : (
                  <ArrowDownRight className="mr-1 h-3 w-3" />
                )}
                {data?.attendanceDeltaVsYesterday ?? 0} vs yesterday
              </Badge>
            </div>
            <div className="flex items-center justify-between rounded-lg bg-slate-50 p-3">
              <div>
                <p className="text-xs text-slate-500">{tDash("todaysRevenue")}</p>
                <p className="text-2xl font-bold text-slate-900">{formatInr(data?.todayRevenue)}</p>
              </div>
              <Badge variant={(data?.revenueDeltaVsYesterday ?? 0) >= 0 ? "success" : "warning"}>
                {formatInr(data?.revenueDeltaVsYesterday)} vs yesterday
              </Badge>
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between">
            <CardTitle>{tDash("paymentDue")}</CardTitle>
            <Badge variant="warning">{formatInr(data?.paymentDueTotal)}</Badge>
          </CardHeader>
          <CardContent>
            <div className="max-h-56 space-y-2 overflow-y-auto">
              {(data?.dueList ?? []).length === 0 ? (
                <p className="py-6 text-center text-sm text-slate-500">All dues cleared.</p>
              ) : (
                data?.dueList.map((d) => (
                  <div
                    key={d.studentId}
                    className="flex items-center justify-between rounded-lg border border-slate-100 p-2.5 text-sm"
                  >
                    <div>
                      <p className="font-medium text-slate-900">{d.studentName}</p>
                      <p className="text-xs text-slate-500">
                        {d.memberCode} • Due {formatInr(d.dueAmount)}
                      </p>
                    </div>
                    <Button
                      size="sm"
                      variant="outline"
                      onClick={() =>
                        setDueModalTarget({
                          studentId: d.studentId,
                          name: d.studentName,
                          amount: d.dueAmount,
                        })
                      }
                    >
                      Collect Due
                    </Button>
                  </div>
                ))
              )}
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="flex flex-row items-center justify-between">
            <CardTitle>{tDash("newRequests")}</CardTitle>
            <Badge variant="info">{data?.pendingQrRequests.length ?? 0}</Badge>
          </CardHeader>
          <CardContent>
            <div className="max-h-56 space-y-2 overflow-y-auto">
              {(data?.pendingQrRequests ?? []).length === 0 ? (
                <p className="py-6 text-center text-sm text-slate-500">No pending QR registrations.</p>
              ) : (
                data?.pendingQrRequests.map((req) => (
                  <div
                    key={req.studentId}
                    className="flex items-center justify-between rounded-lg border border-slate-100 p-2.5 text-sm"
                  >
                    <div>
                      <p className="font-medium text-slate-900">{req.name}</p>
                      <p className="text-xs text-slate-500">{req.phone}</p>
                    </div>
                    <div className="flex gap-1.5">
                      <Button
                        size="sm"
                        variant="success"
                        onClick={() => setApproveTarget({ studentId: req.studentId, name: req.name })}
                      >
                        <Check className="h-3.5 w-3.5" />
                        Approve
                      </Button>
                      <Button
                        size="sm"
                        variant="destructive"
                        aria-label={`Reject ${req.name}`}
                        onClick={() => rejectMutation.mutate(req.studentId)}
                      >
                        <X className="h-3.5 w-3.5" />
                      </Button>
                    </div>
                  </div>
                ))
              )}
            </div>
          </CardContent>
        </Card>
      </div>

      {/* Charts: Student Growth Month Wise & Revenue Last 3 Months */}
      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Student Growth Month Wise</CardTitle>
          </CardHeader>
          <CardContent className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={data?.monthlyStudentGrowth ?? []}>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                <XAxis dataKey="month" fontSize={12} />
                <YAxis fontSize={12} />
                <Tooltip />
                <Bar dataKey="count" fill="#2563eb" radius={[6, 6, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Revenue (Last 3 Months)</CardTitle>
          </CardHeader>
          <CardContent className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={data?.revenueLast3Months ?? []}>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                <XAxis dataKey="month" fontSize={12} />
                <YAxis fontSize={12} />
                <Tooltip />
                <Bar dataKey="revenue" fill="#059669" radius={[6, 6, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </CardContent>
        </Card>
      </div>

      {/* Upcoming Subscription End + Recent Students */}
      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>{tDash("upcomingEnd")}</CardTitle>
            <div role="tablist" aria-label="Expiry buckets" className="flex flex-wrap gap-1.5 pt-2">
              {(
                [
                  { id: "1_TO_3", label: `1 to 3 days (${data?.upcomingSubscriptionEnd.oneToThreeDays ?? 0})` },
                  { id: "4_TO_5", label: `4 to 5 days (${data?.upcomingSubscriptionEnd.fourToFiveDays ?? 0})` },
                  { id: "BUFFER", label: `Buffer days (${data?.upcomingSubscriptionEnd.bufferDays ?? 0})` },
                  { id: "EXPIRED", label: `Expired (${data?.upcomingSubscriptionEnd.expired ?? 0})` },
                ] as const
              ).map((tab) => (
                <button
                  key={tab.id}
                  role="tab"
                  type="button"
                  aria-selected={expiryTab === tab.id}
                  onClick={() => setExpiryTab(tab.id)}
                  className={`min-h-9 rounded-lg px-3 text-xs font-medium cursor-pointer ${
                    expiryTab === tab.id
                      ? "bg-slate-900 text-white"
                      : "bg-slate-100 text-slate-700 hover:bg-slate-200"
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>
          </CardHeader>
          <CardContent>
            <div className="max-h-72 space-y-2 overflow-y-auto">
              {filteredExpiryItems.length === 0 ? (
                <p className="py-6 text-center text-sm text-slate-500">No students in this bucket.</p>
              ) : (
                filteredExpiryItems.map((st) => (
                  <div
                    key={st.id}
                    className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-100 p-2.5 text-sm"
                  >
                    <div>
                      <p className="font-medium text-slate-900">
                        {st.name} <span className="text-xs text-slate-500">({st.seatCode})</span>
                      </p>
                      <p className="text-xs text-slate-500">
                        Ends {formatDateShort(st.endDate)} • {st.phone}
                      </p>
                    </div>
                    <div className="flex gap-1.5">
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={() => sendReminderMutation.mutate(st.id)}
                      >
                        <Send className="h-3 w-3" />
                        WA Reminder
                      </Button>
                      <Button
                        size="sm"
                        variant="primary"
                        onClick={() =>
                          setRenewTarget({ studentId: st.id, name: st.name, endDate: st.endDate })
                        }
                      >
                        Renew
                      </Button>
                    </div>
                  </div>
                ))
              )}
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>{tDash("recentStudents")}</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="table-wrapper" tabIndex={0} role="region" aria-label="Recent students">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-600">
                  <tr>
                    <th scope="col" className="px-3 py-2">Member</th>
                    <th scope="col" className="px-3 py-2">Phone</th>
                    <th scope="col" className="px-3 py-2">Status</th>
                    <th scope="col" className="px-3 py-2">Expiry</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {(data?.recentStudents ?? []).map((st) => (
                    <tr key={st.studentId}>
                      <th scope="row" className="px-3 py-2.5 font-medium text-slate-900">
                        {st.name}
                        <span className="block text-xs font-normal text-slate-500">{st.memberCode}</span>
                      </th>
                      <td className="px-3 py-2.5 text-slate-600">{st.phone}</td>
                      <td className="px-3 py-2.5">
                        <Badge variant={st.status === "ACTIVE" ? "success" : "warning"}>{st.status}</Badge>
                      </td>
                      <td className="px-3 py-2.5 text-slate-600">{formatDateShort(st.endDate)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </CardContent>
        </Card>
      </div>

      <CollectDueModal
        open={Boolean(dueModalTarget)}
        onClose={() => setDueModalTarget(null)}
        studentId={dueModalTarget?.studentId ?? null}
        studentName={dueModalTarget?.name}
        dueAmount={dueModalTarget?.amount ?? 0}
      />

      <RenewSubscriptionModal
        open={Boolean(renewTarget)}
        onClose={() => setRenewTarget(null)}
        studentId={renewTarget?.studentId ?? null}
        studentName={renewTarget?.name}
        currentEndDate={renewTarget?.endDate}
      />

      <NativeDialog
        open={Boolean(approveTarget)}
        onClose={() => setApproveTarget(null)}
        title={`Approve QR Registration: ${approveTarget?.name ?? ""}`}
        size="lg"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (approveShiftIds.length === 0) {
              notify("Select at least one shift before approving.", "error");
              return;
            }
            if (approveEnd < approveStart) {
              notify("End date must be on or after start date.", "error");
              return;
            }
            approveMutation.mutate();
          }}
          className="space-y-4"
        >
          <fieldset className="rounded-lg border border-slate-200 p-3">
            <legend className="px-1 text-sm font-medium">Assign Shift(s)</legend>
            <div className="mt-1 grid gap-2 sm:grid-cols-2">
              {(shiftsQuery.data ?? [])
                .filter((s) => s.active)
                .map((s) => (
                  <label key={s.id} className="flex items-center gap-2 text-sm cursor-pointer">
                    <input
                      type="checkbox"
                      checked={approveShiftIds.includes(s.id)}
                      onChange={() => {
                        const next = approveShiftIds.includes(s.id)
                          ? approveShiftIds.filter((id) => id !== s.id)
                          : [...approveShiftIds, s.id];
                        setApproveShiftIds(next);
                        setApproveSeatId("");
                        if (shiftsQuery.data) {
                          const sumFee = shiftsQuery.data
                            .filter((sh) => next.includes(sh.id))
                            .reduce((acc, sh) => acc + Number(sh.defaultFee), 0);
                          setApproveFee(String(sumFee));
                          setApprovePaid(String(sumFee));
                        }
                      }}
                    />
                    {s.name} ({formatInr(s.defaultFee)})
                  </label>
                ))}
            </div>
          </fieldset>

          <div>
            <Label htmlFor="approve-seat">Available Seat *</Label>
            <Select
              id="approve-seat"
              value={approveSeatId}
              onChange={(e) => setApproveSeatId(e.target.value)}
              required
            >
              <option value="">Select seat...</option>
              {(availableSeatsQuery.data ?? []).map((seat) => (
                <option key={seat.seatId} value={seat.seatId}>
                  {seat.seatCode}
                </option>
              ))}
            </Select>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <Label htmlFor="ap-start">Start Date</Label>
              <Input id="ap-start" type="date" value={approveStart} onChange={(e) => setApproveStart(e.target.value)} required />
            </div>
            <div>
              <Label htmlFor="ap-end">End Date</Label>
              <Input id="ap-end" type="date" value={approveEnd} onChange={(e) => setApproveEnd(e.target.value)} required />
            </div>
            <div>
              <Label htmlFor="ap-fee">Total Fee</Label>
              <Input id="ap-fee" type="number" value={approveFee} onChange={(e) => setApproveFee(e.target.value)} required />
            </div>
            <div>
              <Label htmlFor="ap-paid">Amount Paid</Label>
              <Input id="ap-paid" type="number" value={approvePaid} onChange={(e) => setApprovePaid(e.target.value)} required />
            </div>
          </div>

          <div>
            <Label htmlFor="ap-mode">Payment Mode</Label>
            <Select
              id="ap-mode"
              value={approveMode}
              onChange={(e) => setApproveMode(e.target.value as PaymentMode)}
            >
              <option value="UPI">UPI</option>
              <option value="CASH">Cash</option>
              <option value="BANK_TRANSFER">Bank Transfer</option>
              <option value="CARD">Card</option>
            </Select>
          </div>

          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setApproveTarget(null)}>
              Cancel
            </Button>
            <Button type="submit" variant="primary" disabled={approveMutation.isPending}>
              {approveMutation.isPending ? "Approving..." : "Approve & Assign Seat"}
            </Button>
          </div>
        </form>
      </NativeDialog>
    </div>
  );
}
