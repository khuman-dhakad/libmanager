"use client";

import * as React from "react";
import { useQuery } from "@tanstack/react-query";
import { Download, Search } from "lucide-react";
import { apiFetch, ApiError, downloadWithAuth } from "@/lib/api";
import type { CursorPage, DailyReport, StudentSummaryItem } from "@/lib/types";
import { formatDateShort, formatInr, todayIsoDate } from "@/lib/utils";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/form-controls";
import { QueryErrorState } from "@/components/ui/query-error-state";
import { useToast } from "@/components/ui/toast";

export default function DailyReportPage() {
  const { notify } = useToast();
  const [date, setDate] = React.useState(todayIsoDate());
  const [search, setSearch] = React.useState("");
  const [debouncedSearch, setDebouncedSearch] = React.useState("");
  const [filterType, setFilterType] = React.useState<"ALL" | "FIXED" | "FLOATING">("ALL");
  const [exporting, setExporting] = React.useState<"pdf" | "csv" | null>(null);

  React.useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedSearch(search.trim()), 250);
    return () => window.clearTimeout(timer);
  }, [search]);

  const reportQuery = useQuery({
    queryKey: ["daily-report", date],
    queryFn: () => apiFetch<DailyReport>(`/api/v1/reports/daily?date=${encodeURIComponent(date)}`),
  });

  const auditStudentsQuery = useQuery({
    queryKey: ["report-audit-students", filterType, debouncedSearch],
    queryFn: () => {
      const params = new URLSearchParams({
        filter: filterType === "FLOATING" ? "FLOATING" : "ALL",
        limit: "100",
      });
      if (debouncedSearch) params.set("q", debouncedSearch);
      return apiFetch<CursorPage<StudentSummaryItem>>(`/api/v1/students?${params.toString()}`);
    },
  });

  const auditStudents = React.useMemo(() => {
    const items = auditStudentsQuery.data?.items ?? [];
    if (filterType === "FIXED") {
      return items.filter((st) => st.enrollmentType === "FIXED");
    }
    return items;
  }, [auditStudentsQuery.data?.items, filterType]);

  const handleExport = async (format: "pdf" | "csv") => {
    setExporting(format);
    try {
      await downloadWithAuth(
        `/api/v1/reports/daily/export?date=${encodeURIComponent(date)}&format=${format}`,
        `daily-report-${date}.${format}`
      );
      notify(`Downloaded ${format.toUpperCase()} report`);
    } catch (err) {
      notify(
        err instanceof ApiError
          ? err.status === 403
            ? "PDF/CSV exports require Mini or Pro plan."
            : err.detail
          : "Export failed",
        "error"
      );
    } finally {
      setExporting(null);
    }
  };

  const report = reportQuery.data;
  const filteredActivities = React.useMemo(() => {
    const list = report?.activities ?? [];
    const q = search.trim().toLowerCase();
    return list.filter((item) => {
      const hay = `${item.action} ${item.details}`.toLowerCase();
      if (filterType === "FIXED" && hay.includes("floating")) return false;
      if (filterType === "FLOATING" && !hay.includes("floating")) return false;
      if (q && !hay.includes(q)) return false;
      return true;
    });
  }, [report?.activities, search, filterType]);

  if (reportQuery.isError) {
    return (
      <QueryErrorState
        error={reportQuery.error}
        onRetry={() => {
          void reportQuery.refetch();
        }}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-slate-900">Daily Report &amp; Activity Audit</h1>
          <p className="text-sm text-slate-500">
            End-of-day cash tally, renewals, admissions, and audit export
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <label htmlFor="report-date" className="visually-hidden">
            Report Date
          </label>
          <Input
            id="report-date"
            type="date"
            value={date}
            onChange={(e) => setDate(e.target.value)}
            className="w-44"
          />
          <Button
            variant="outline"
            disabled={exporting !== null}
            onClick={() => handleExport("csv")}
          >
            <Download className="h-4 w-4" />
            {exporting === "csv" ? "Exporting..." : "Download CSV"}
          </Button>
          <Button
            variant="primary"
            disabled={exporting !== null}
            onClick={() => handleExport("pdf")}
          >
            <Download className="h-4 w-4" />
            {exporting === "pdf" ? "Exporting..." : "Download PDF"}
          </Button>
        </div>
      </div>

      {/* 5 Summary Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-5">
        <Card>
          <CardHeader>
            <CardTitle className="text-xs font-semibold uppercase text-slate-500">
              Today&apos;s Collection
            </CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold text-emerald-700">
              {formatInr(report?.todaysCollection ?? 0)}
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-xs font-semibold uppercase text-slate-500">Due Paid</CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold text-slate-900">{formatInr(report?.duePaid ?? 0)}</p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-xs font-semibold uppercase text-slate-500">
              Subscription Renew
            </CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold text-slate-900">{report?.subscriptionRenew ?? 0}</p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-xs font-semibold uppercase text-slate-500">
              New Students
            </CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold text-blue-700">{report?.newStudents ?? 0}</p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle className="text-xs font-semibold uppercase text-slate-500">
              Subscription Ended
            </CardTitle>
          </CardHeader>
          <CardContent>
            <p className="text-2xl font-bold text-amber-700">{report?.subscriptionEnded ?? 0}</p>
          </CardContent>
        </Card>
      </div>

      {/* Filter & Search Bar */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2" role="group" aria-label="Enrollment filter">
          {(["ALL", "FIXED", "FLOATING"] as const).map((t) => (
            <Button
              key={t}
              variant={filterType === t ? "primary" : "outline"}
              size="sm"
              onClick={() => setFilterType(t)}
            >
              {t === "ALL" ? "All" : t === "FIXED" ? "Fixed" : "Floating"}
            </Button>
          ))}
        </div>
        <div className="relative w-full sm:w-72">
          <Search className="pointer-events-none absolute left-3 top-3.5 h-4 w-4 text-slate-400" />
          <label htmlFor="report-search" className="visually-hidden">
            Search activities or students
          </label>
          <Input
            id="report-search"
            placeholder="Search audit log or student..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            className="pl-9"
          />
        </div>
      </div>

      {/* Daily Activity Stream */}
      <Card>
        <CardHeader>
          <CardTitle>Activity Timeline ({formatDateShort(date)})</CardTitle>
        </CardHeader>
        <CardContent className="p-0">
          <div
            className="table-wrapper"
            role="region"
            tabIndex={0}
            aria-label="Daily activity audit log"
          >
            <table className="w-full border-collapse text-left text-sm">
              <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500">
                <tr>
                  <th scope="col" className="px-4 py-3 font-semibold">Time (IST)</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Action</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Details</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {filteredActivities.length > 0 ? (
                  filteredActivities.map((act, i) => (
                    <tr key={`${act.timeIst}-${act.action}-${i}`} className="hover:bg-slate-50">
                      <td className="whitespace-nowrap px-4 py-3 font-mono text-xs text-slate-600">
                        {act.timeIst}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <Badge variant="info">{act.action}</Badge>
                      </td>
                      <td className="px-4 py-3 text-slate-800">{act.details}</td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={3} className="px-4 py-8 text-center text-slate-400">
                      No recorded events match your filter on {formatDateShort(date)}.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </CardContent>
      </Card>

      {/* Searchable Student Audit Snapshot */}
      <Card>
        <CardHeader>
          <CardTitle>Student Audit Snapshot ({filterType})</CardTitle>
        </CardHeader>
        <CardContent className="p-0">
          <div
            className="table-wrapper"
            role="region"
            tabIndex={0}
            aria-label="Student audit list"
          >
            <table className="w-full border-collapse text-left text-sm">
              <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500">
                <tr>
                  <th scope="col" className="px-4 py-3 font-semibold">Code</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Student</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Type</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Seat / Shift</th>
                  <th scope="col" className="px-4 py-3 font-semibold">Status</th>
                  <th scope="col" className="px-4 py-3 font-semibold">End Date</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {auditStudents.length > 0 ? (
                  auditStudents.map((st) => (
                    <tr key={st.id} className="hover:bg-slate-50">
                      <td className="whitespace-nowrap px-4 py-3 font-mono text-xs text-slate-600">
                        {st.memberCode}
                      </td>
                      <td className="px-4 py-3 font-medium text-slate-900">
                        {st.name}
                        <span className="block text-xs font-normal text-slate-500">{st.phone}</span>
                      </td>
                      <td className="px-4 py-3">
                        <Badge variant={st.enrollmentType === "FLOATING" ? "purple" : "default"}>
                          {st.enrollmentType}
                        </Badge>
                      </td>
                      <td className="px-4 py-3 text-slate-700">
                        {st.seatCode} · {st.shiftSummary}
                      </td>
                      <td className="px-4 py-3">
                        <Badge
                          variant={
                            st.status === "ACTIVE"
                              ? "success"
                              : st.status === "EXPIRING_SOON" || st.status === "BUFFER"
                                ? "warning"
                                : "danger"
                          }
                        >
                          {st.status}
                        </Badge>
                      </td>
                      <td className="whitespace-nowrap px-4 py-3 text-slate-600">
                        {formatDateShort(st.endDate)}
                      </td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={6} className="px-4 py-8 text-center text-slate-400">
                      No matching students.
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
