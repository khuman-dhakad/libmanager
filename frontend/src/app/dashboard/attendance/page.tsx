"use client";

import * as React from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { Download, QrCode, UserCheck } from "lucide-react";
import { Card, CardContent, CardHeader } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { NativeDialog } from "@/components/ui/dialog";
import { Input, Label, Select } from "@/components/ui/form-controls";
import { QueryErrorState } from "@/components/ui/query-error-state";
import { useToast } from "@/components/ui/toast";
import { apiFetch, ApiError, downloadWithAuth } from "@/lib/api";
import type { AttendanceItem, CursorPage, EnrollmentType, Shift, StudentSummaryItem } from "@/lib/types";
import { todayIsoDate } from "@/lib/utils";

export default function AttendancePage() {
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [date, setDate] = React.useState(todayIsoDate);
  const [shiftId, setShiftId] = React.useState("");
  const [enrollmentType, setEnrollmentType] = React.useState<"ALL" | EnrollmentType>("ALL");
  const [search, setSearch] = React.useState("");
  const [debouncedSearch, setDebouncedSearch] = React.useState("");
  const [markModalOpen, setMarkModalOpen] = React.useState(false);
  const [qrModalOpen, setQrModalOpen] = React.useState(false);
  const [markStudentId, setMarkStudentId] = React.useState("");
  const [markShiftId, setMarkShiftId] = React.useState("");

  React.useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedSearch(search.trim()), 250);
    return () => window.clearTimeout(timer);
  }, [search]);

  React.useEffect(() => {
    if (!markModalOpen) return;
    setMarkStudentId("");
    setMarkShiftId("");
  }, [markModalOpen]);

  const shiftsQuery = useQuery({
    queryKey: ["settings-shifts"],
    queryFn: () => apiFetch<Shift[]>("/api/v1/settings/shifts"),
  });

  const attendanceQuery = useQuery({
    queryKey: ["attendance", date, shiftId, enrollmentType, debouncedSearch],
    queryFn: () => {
      const params = new URLSearchParams({ date, limit: "100" });
      if (shiftId) params.set("shiftId", shiftId);
      if (enrollmentType !== "ALL") params.set("enrollmentType", enrollmentType);
      if (debouncedSearch) params.set("search", debouncedSearch);
      return apiFetch<CursorPage<AttendanceItem>>(`/api/v1/attendance?${params.toString()}`);
    },
  });

  const studentsSearchQuery = useQuery({
    queryKey: ["attendance-student-lookup"],
    queryFn: () => apiFetch<CursorPage<StudentSummaryItem>>("/api/v1/students?limit=50"),
    enabled: markModalOpen,
  });

  const qrTokenQuery = useQuery({
    queryKey: ["attendance-qr-token"],
    queryFn: () => apiFetch<{ qrToken: string }>("/api/v1/attendance/qr-token"),
    enabled: qrModalOpen,
  });

  const checkInMutation = useMutation({
    mutationFn: () =>
      apiFetch("/api/v1/attendance/check-in", {
        method: "POST",
        body: JSON.stringify({
          studentId: markStudentId,
          shiftId: markShiftId || null,
          source: "ADMIN_MANUAL",
        }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["attendance"] });
      queryClient.invalidateQueries({ queryKey: ["dashboard-overview"] });
      setMarkModalOpen(false);
      notify("Attendance checked in.");
    },
    onError: (err) => notify(err instanceof ApiError ? err.detail : "Check-in failed", "error"),
  });

  const checkOutMutation = useMutation({
    mutationFn: (item: AttendanceItem) =>
      apiFetch("/api/v1/attendance/check-out", {
        method: "POST",
        body: JSON.stringify({
          studentId: item.studentId,
          shiftId: item.shiftId,
        }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["attendance"] });
      notify("Check-out recorded.");
    },
    onError: (err) => notify(err instanceof ApiError ? err.detail : "Check-out failed", "error"),
  });

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-bold text-slate-900">Attendance Logs</h1>
        <div className="flex flex-wrap gap-2">
          <Button variant="outline" onClick={() => setQrModalOpen(true)}>
            <QrCode className="h-4 w-4" />
            Today&apos;s QR Token
          </Button>
          <Button
            variant="outline"
            onClick={async () => {
              try {
                await downloadWithAuth(
                  `/api/v1/attendance/export?date=${encodeURIComponent(date)}`,
                  `attendance-${date}.csv`
                );
                notify("Attendance CSV downloaded.");
              } catch (err) {
                notify(err instanceof ApiError ? err.detail : "CSV export failed", "error");
              }
            }}
          >
            <Download className="h-4 w-4" />
            Download CSV
          </Button>
          <Button variant="primary" onClick={() => setMarkModalOpen(true)}>
            <UserCheck className="h-4 w-4" />
            Mark Attendance
          </Button>
        </div>
      </div>

      <Card>
        <CardHeader>
          <div className="flex flex-wrap items-center gap-3">
            <div>
              <Label htmlFor="att-date">Date</Label>
              <Input
                id="att-date"
                type="date"
                value={date}
                onChange={(e) => setDate(e.target.value)}
                className="w-44"
              />
            </div>
            <div>
              <Label htmlFor="att-shift">Shift</Label>
              <Select
                id="att-shift"
                value={shiftId}
                onChange={(e) => setShiftId(e.target.value)}
                className="w-48"
              >
                <option value="">All Shifts</option>
                {(shiftsQuery.data ?? []).map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name}
                  </option>
                ))}
              </Select>
            </div>
            <div className="flex-1 min-w-52">
              <Label htmlFor="att-search">Search Student</Label>
              <Input
                id="att-search"
                type="search"
                placeholder="Name, phone, or member ID..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
            </div>
          </div>

          <div role="tablist" aria-label="Enrollment type filter" className="flex gap-2 pt-3">
            {(["ALL", "FIXED", "FLOATING"] as const).map((tab) => (
              <button
                key={tab}
                type="button"
                role="tab"
                aria-selected={enrollmentType === tab}
                onClick={() => setEnrollmentType(tab)}
                className={`min-h-9 rounded-lg px-3.5 text-xs font-medium cursor-pointer ${
                  enrollmentType === tab
                    ? "bg-slate-900 text-white"
                    : "bg-slate-100 text-slate-700 hover:bg-slate-200"
                }`}
              >
                {tab === "ALL" ? "All" : tab === "FIXED" ? "Fixed students" : "Floating students"}
              </button>
            ))}
          </div>
        </CardHeader>

        <CardContent>
          {attendanceQuery.isError ? (
            <QueryErrorState
              error={attendanceQuery.error}
              onRetry={() => {
                void attendanceQuery.refetch();
              }}
            />
          ) : (
            <div className="table-wrapper" tabIndex={0} role="region" aria-label="Attendance records">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-600">
                  <tr>
                    <th scope="col" className="px-3 py-2.5">Student</th>
                    <th scope="col" className="px-3 py-2.5">Type</th>
                    <th scope="col" className="px-3 py-2.5">Check-In</th>
                    <th scope="col" className="px-3 py-2.5">Check-Out</th>
                    <th scope="col" className="px-3 py-2.5">Source</th>
                    <th scope="col" className="px-3 py-2.5">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {attendanceQuery.isLoading ? (
                    <tr>
                      <td colSpan={6} className="px-3 py-8 text-center text-slate-500">
                        Loading attendance records...
                      </td>
                    </tr>
                  ) : (attendanceQuery.data?.items ?? []).length === 0 ? (
                    <tr>
                      <td colSpan={6} className="px-3 py-8 text-center text-slate-500">
                        No attendance records found for {date}.
                      </td>
                    </tr>
                  ) : (
                  attendanceQuery.data?.items.map((item) => (
                    <tr key={item.id}>
                      <th scope="row" className="px-3 py-2.5 font-medium text-slate-900">
                        {item.studentName}
                        <span className="block text-xs font-normal text-slate-500">{item.memberCode}</span>
                      </th>
                      <td className="px-3 py-2.5">
                        <Badge variant={item.enrollmentType === "FIXED" ? "info" : "purple"}>
                          {item.enrollmentType}
                        </Badge>
                      </td>
                      <td className="px-3 py-2.5 text-slate-700">
                        {new Date(item.checkInAt).toLocaleTimeString("en-IN", { hour: "2-digit", minute: "2-digit" })}
                      </td>
                      <td className="px-3 py-2.5 text-slate-700">
                        {item.checkOutAt
                          ? new Date(item.checkOutAt).toLocaleTimeString("en-IN", { hour: "2-digit", minute: "2-digit" })
                          : "-"}
                      </td>
                      <td className="px-3 py-2.5 text-xs text-slate-600">{item.source}</td>
                      <td className="px-3 py-2.5">
                        {!item.checkOutAt ? (
                          <Button size="sm" variant="outline" onClick={() => checkOutMutation.mutate(item)}>
                            Check Out
                          </Button>
                        ) : (
                          <Badge variant="success">Completed</Badge>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
          )}
        </CardContent>
      </Card>

      <NativeDialog
        open={markModalOpen}
        onClose={() => setMarkModalOpen(false)}
        title="Mark Manual Attendance"
        size="md"
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!markStudentId) {
              notify("Select a student first.", "error");
              return;
            }
            checkInMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <Label htmlFor="mark-st">Student *</Label>
            <Select
              id="mark-st"
              value={markStudentId}
              onChange={(e) => setMarkStudentId(e.target.value)}
              required
            >
              <option value="">Select student...</option>
              {(studentsSearchQuery.data?.items ?? []).map((st) => (
                <option key={st.id} value={st.id}>
                  {st.name} ({st.memberCode}) — {st.seatCode}
                </option>
              ))}
            </Select>
          </div>
          <div>
            <Label htmlFor="mark-sh">Shift (Optional for Floating)</Label>
            <Select
              id="mark-sh"
              value={markShiftId}
              onChange={(e) => setMarkShiftId(e.target.value)}
            >
              <option value="">No specific shift / Floating</option>
              {(shiftsQuery.data ?? []).map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </Select>
          </div>
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setMarkModalOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" variant="primary" disabled={checkInMutation.isPending}>
              {checkInMutation.isPending ? "Marking..." : "Check In"}
            </Button>
          </div>
        </form>
      </NativeDialog>

      <NativeDialog
        open={qrModalOpen}
        onClose={() => setQrModalOpen(false)}
        title="Daily Rotating Branch QR Check-In Token"
        description="Students scan or enter this daily IST token in the Student PWA to mark QR_SCAN attendance."
        size="md"
      >
        <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 text-center">
          <p className="text-xs uppercase tracking-wide text-slate-500">Valid Today ({todayIsoDate()})</p>
          <p className="mt-2 select-all font-mono text-lg font-bold tracking-wider text-slate-900">
            {qrTokenQuery.data?.qrToken ?? "Loading..."}
          </p>
        </div>
      </NativeDialog>
    </div>
  );
}
