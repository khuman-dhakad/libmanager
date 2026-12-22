"use client";

import * as React from "react";
import { useInfiniteQuery, useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import {
  type ColumnDef,
  type VisibilityState,
  flexRender,
  getCoreRowModel,
  getSortedRowModel,
  type SortingState,
  useReactTable,
} from "@tanstack/react-table";
import { useVirtualizer } from "@tanstack/react-virtual";
import { Columns3, Download, FileUp, RefreshCw, Search } from "lucide-react";
import { Card, CardContent, CardHeader } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Badge } from "@/components/ui/badge";
import { NativeDialog } from "@/components/ui/dialog";
import { Input, Label, Select } from "@/components/ui/form-controls";
import { RenewSubscriptionModal } from "@/components/modals/RenewSubscriptionModal";
import { useToast } from "@/components/ui/toast";
import { apiFetch, ApiError, downloadWithAuth } from "@/lib/api";
import type { CursorPage, StudentDetail, StudentStatus, StudentSummaryItem } from "@/lib/types";
import { formatDateShort, formatInr } from "@/lib/utils";

type FilterTab = "ALL" | "FLOATING" | "MULTIPLE_SHIFT" | "FULL_DAY";

export default function StudentsPage() {
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [filter, setFilter] = React.useState<FilterTab>("ALL");
  const [statusFilter, setStatusFilter] = React.useState<"" | StudentStatus>("");
  const [searchTerm, setSearchTerm] = React.useState("");
  const [debouncedSearch, setDebouncedSearch] = React.useState("");
  const [sorting, setSorting] = React.useState<SortingState>([]);
  const [columnVisibility, setColumnVisibility] = React.useState<VisibilityState>({});
  const [showColMenu, setShowColMenu] = React.useState(false);

  const [selectedStudentId, setSelectedStudentId] = React.useState<string | null>(null);
  const [renewOpen, setRenewOpen] = React.useState(false);
  const [bulkOpen, setBulkOpen] = React.useState(false);
  const [bulkFile, setBulkFile] = React.useState<File | null>(null);
  const [bulkJobId, setBulkJobId] = React.useState<string | null>(null);

  React.useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch(searchTerm.trim());
    }, 250);
    return () => window.clearTimeout(timer);
  }, [searchTerm]);

  React.useEffect(() => {
    if (!showColMenu) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setShowColMenu(false);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [showColMenu]);

  const studentsQuery = useInfiniteQuery({
    queryKey: ["students", filter, statusFilter, debouncedSearch],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam }) => {
      const params = new URLSearchParams({ filter, limit: "50" });
      if (statusFilter) params.set("status", statusFilter);
      if (debouncedSearch) params.set("q", debouncedSearch);
      if (pageParam) params.set("cursor", pageParam);
      return apiFetch<CursorPage<StudentSummaryItem>>(`/api/v1/students?${params.toString()}`);
    },
    getNextPageParam: (lastPage) => (lastPage.hasMore ? lastPage.nextCursor : undefined),
  });

  const flatRows = React.useMemo(
    () => studentsQuery.data?.pages.flatMap((p) => p.items) ?? [],
    [studentsQuery.data]
  );

  const detailQuery = useQuery({
    queryKey: ["student-detail", selectedStudentId],
    queryFn: () => apiFetch<StudentDetail>(`/api/v1/students/${selectedStudentId}`),
    enabled: Boolean(selectedStudentId),
  });

  const bulkJobStatusQuery = useQuery({
    queryKey: ["bulk-import-job", bulkJobId],
    queryFn: () =>
      apiFetch<{
        id: string;
        status: string;
        totalRows: number;
        importedRows: number;
        failedRows: number;
      }>(`/api/v1/students/bulk-import/${bulkJobId}`),
    enabled: Boolean(bulkJobId),
    refetchInterval: (q) =>
      q.state.data?.status === "PENDING" || q.state.data?.status === "PROCESSING" ? 1500 : false,
  });

  const bulkUploadMutation = useMutation({
    mutationFn: async (file: File) => {
      const formData = new FormData();
      formData.append("file", file);
      return apiFetch<{ id: string }>("/api/v1/students/bulk-import", {
        method: "POST",
        body: formData,
      });
    },
    onSuccess: (data) => {
      setBulkJobId(data.id);
      queryClient.invalidateQueries({ queryKey: ["students"] });
      notify("CSV import job queued.");
    },
    onError: (err) => notify(err instanceof ApiError ? err.detail : "Import failed", "error"),
  });

  const columns = React.useMemo<ColumnDef<StudentSummaryItem>[]>(
    () => [
      {
        accessorKey: "memberCode",
        header: "Member ID",
        cell: ({ row }) => <span className="font-mono text-xs font-semibold">{row.original.memberCode}</span>,
      },
      {
        accessorKey: "name",
        header: "Student Name",
        cell: ({ row }) => (
          <div>
            <p className="font-medium text-slate-900">{row.original.name}</p>
            <p className="text-xs text-slate-500">{row.original.phone}</p>
          </div>
        ),
      },
      {
        accessorKey: "seatCode",
        header: "Seat",
        cell: ({ row }) => <Badge variant="default">{row.original.seatCode}</Badge>,
      },
      {
        accessorKey: "shiftSummary",
        header: "Shift(s)",
      },
      {
        accessorKey: "status",
        header: "Status",
        cell: ({ row }) => (
          <Badge
            variant={
              row.original.status === "ACTIVE"
                ? "success"
                : row.original.status === "EXPIRED"
                  ? "danger"
                  : "warning"
            }
          >
            {row.original.status}
          </Badge>
        ),
      },
      {
        accessorKey: "endDate",
        header: "Expiry Date",
        cell: ({ row }) => formatDateShort(row.original.endDate),
      },
    ],
    []
  );

  const table = useReactTable({
    data: flatRows,
    columns,
    state: { sorting, columnVisibility },
    onSortingChange: setSorting,
    onColumnVisibilityChange: setColumnVisibility,
    getCoreRowModel: getCoreRowModel(),
    getSortedRowModel: getSortedRowModel(),
  });

  const tableRows = table.getRowModel().rows;
  const scrollContainerRef = React.useRef<HTMLDivElement>(null);

  const rowVirtualizer = useVirtualizer({
    count: tableRows.length,
    getScrollElement: () => scrollContainerRef.current,
    estimateSize: () => 56,
    overscan: 12,
  });

  const handleDownloadReceipt = async (studentId: string, paymentId: string) => {
    try {
      const res = await apiFetch<{ url: string }>(
        `/api/v1/students/${studentId}/payments/${paymentId}/receipt-url`
      );
      window.open(res.url, "_blank", "noopener,noreferrer");
    } catch (err) {
      notify(err instanceof ApiError ? err.detail : "Receipt URL unavailable", "error");
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-bold text-slate-900">Students Directory</h1>
        <div className="flex flex-wrap gap-2">
          <Button variant="outline" onClick={() => setBulkOpen(true)}>
            <FileUp className="h-4 w-4" />
            Bulk CSV Import
          </Button>
          <div className="relative">
            <Button variant="outline" onClick={() => setShowColMenu((v) => !v)}>
              <Columns3 className="h-4 w-4" />
              Columns
            </Button>
            {showColMenu ? (
              <div className="absolute right-0 z-30 mt-2 w-48 rounded-xl border border-slate-200 bg-white p-2 shadow-lg">
                {table.getAllLeafColumns().map((col) => (
                  <label key={col.id} className="flex items-center gap-2 rounded px-2 py-1 text-xs cursor-pointer hover:bg-slate-50">
                    <input
                      type="checkbox"
                      checked={col.getIsVisible()}
                      onChange={col.getToggleVisibilityHandler()}
                    />
                    {String(col.columnDef.header)}
                  </label>
                ))}
              </div>
            ) : null}
          </div>
        </div>
      </div>

      <Card>
        <CardHeader className="space-y-3">
          <div role="tablist" aria-label="Shift filters" className="flex flex-wrap gap-2">
            {(
              [
                { id: "ALL", label: "All Shift" },
                { id: "FLOATING", label: "Floating Shift" },
                { id: "MULTIPLE_SHIFT", label: "Multiple Shift" },
                { id: "FULL_DAY", label: "Full Day Shift" },
              ] as const
            ).map((tab) => (
              <button
                key={tab.id}
                type="button"
                role="tab"
                aria-selected={filter === tab.id}
                onClick={() => setFilter(tab.id)}
                className={`min-h-9 rounded-lg px-3.5 text-xs font-medium cursor-pointer ${
                  filter === tab.id
                    ? "bg-slate-900 text-white"
                    : "bg-slate-100 text-slate-700 hover:bg-slate-200"
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>

          <div className="flex flex-wrap gap-3">
            <div className="relative flex-1 min-w-60">
              <Search className="pointer-events-none absolute left-3 top-3.5 h-4 w-4 text-slate-400" />
              <Input
                type="search"
                aria-label="Search students"
                placeholder="Search name, phone, member ID, seat..."
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
                className="pl-9"
              />
            </div>
            <Select
              aria-label="Filter by subscription status"
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value as "" | StudentStatus)}
              className="w-44"
            >
              <option value="">All Statuses</option>
              <option value="ACTIVE">Active</option>
              <option value="EXPIRING_SOON">Expiring Soon</option>
              <option value="BUFFER">Buffer</option>
              <option value="EXPIRED">Expired</option>
              <option value="INACTIVE">Inactive</option>
            </Select>
          </div>
        </CardHeader>

        <CardContent>
          {/* Virtualized 60fps TanStack Table */}
          <div
            ref={scrollContainerRef}
            tabIndex={0}
            role="region"
            aria-label="Students table"
            className="table-wrapper h-[560px] rounded-lg border border-slate-200"
          >
            <table className="w-full border-collapse text-left text-sm">
              <thead className="sticky top-0 z-10 border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-600">
                {table.getHeaderGroups().map((hg) => (
                  <tr key={hg.id}>
                    {hg.headers.map((header) => (
                      <th key={header.id} scope="col" className="px-3 py-2.5">
                        <button
                          type="button"
                          onClick={header.column.getToggleSortingHandler()}
                          className="flex items-center gap-1 font-semibold uppercase cursor-pointer"
                        >
                          {flexRender(header.column.columnDef.header, header.getContext())}
                          {{ asc: " ↑", desc: " ↓" }[header.column.getIsSorted() as string] ?? ""}
                        </button>
                      </th>
                    ))}
                  </tr>
                ))}
              </thead>
              <tbody
                style={{
                  height: `${rowVirtualizer.getTotalSize()}px`,
                  position: "relative",
                  display: "block",
                }}
              >
                {rowVirtualizer.getVirtualItems().map((virtualRow) => {
                  const row = tableRows[virtualRow.index]!;
                  return (
                    <tr
                      key={row.id}
                      tabIndex={0}
                      onClick={() => setSelectedStudentId(row.original.id)}
                      onKeyDown={(e) => {
                        if (e.key === "Enter" || e.key === " ") {
                          e.preventDefault();
                          setSelectedStudentId(row.original.id);
                        }
                      }}
                      style={{
                        position: "absolute",
                        top: 0,
                        left: 0,
                        width: "100%",
                        height: `${virtualRow.size}px`,
                        transform: `translateY(${virtualRow.start}px)`,
                        display: "table",
                        tableLayout: "fixed",
                      }}
                      className="border-b border-slate-100 hover:bg-blue-50/50 focus:bg-blue-50/70 focus:outline-none cursor-pointer"
                    >
                      {row.getVisibleCells().map((cell) => (
                        <td key={cell.id} className="px-3 py-2 align-middle">
                          {flexRender(cell.column.columnDef.cell, cell.getContext())}
                        </td>
                      ))}
                    </tr>
                  );
                })}
              </tbody>
            </table>
            {studentsQuery.isLoading ? (
              <p className="py-12 text-center text-sm text-slate-500">Loading students...</p>
            ) : tableRows.length === 0 ? (
              <p className="py-12 text-center text-sm text-slate-500">
                No students match the current filter.
              </p>
            ) : null}
          </div>

          <div className="mt-3 flex items-center justify-between text-xs text-slate-500">
            <span>Loaded {flatRows.length} student records</span>
            {studentsQuery.hasNextPage ? (
              <Button
                size="sm"
                variant="outline"
                onClick={() => studentsQuery.fetchNextPage()}
                disabled={studentsQuery.isFetchingNextPage}
              >
                {studentsQuery.isFetchingNextPage ? "Loading more..." : "Load More"}
              </Button>
            ) : null}
          </div>
        </CardContent>
      </Card>

      {/* Slide-over Student Detail Drawer */}
      <NativeDialog
        open={Boolean(selectedStudentId)}
        onClose={() => setSelectedStudentId(null)}
        title={detailQuery.data ? `${detailQuery.data.name} (${detailQuery.data.memberCode})` : "Student Details"}
        size="drawer"
      >
        {detailQuery.isLoading ? (
          <p className="text-sm text-slate-500">Loading student profile...</p>
        ) : detailQuery.data ? (
          <div className="space-y-5 text-sm">
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-slate-50 p-3.5">
              <div>
                <p className="font-semibold text-slate-900">{detailQuery.data.phone}</p>
                <p className="text-xs text-slate-500">
                  {detailQuery.data.enrollmentType} • Expires {formatDateShort(detailQuery.data.endDate)}
                </p>
              </div>
              <Button size="sm" variant="primary" onClick={() => setRenewOpen(true)}>
                <RefreshCw className="h-3.5 w-3.5" />
                Renew
              </Button>
            </div>

            <div className="grid grid-cols-2 gap-3 text-xs">
              <div><span className="text-slate-500">Gender:</span> {detailQuery.data.gender}</div>
              <div><span className="text-slate-500">Exam Goal:</span> {detailQuery.data.examGoal ?? "-"}</div>
              <div><span className="text-slate-500">Aadhaar Last 4:</span> {detailQuery.data.aadhaarLast4 ?? "-"}</div>
              <div><span className="text-slate-500">Source:</span> {detailQuery.data.registrationSource}</div>
            </div>

            {(detailQuery.data.photoDownloadUrl || detailQuery.data.aadhaarDocDownloadUrl) ? (
              <div className="flex gap-3">
                {detailQuery.data.photoDownloadUrl ? (
                  <a
                    href={detailQuery.data.photoDownloadUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="text-xs font-medium text-blue-600 underline"
                  >
                    View Student Photo (Signed URL)
                  </a>
                ) : null}
                {detailQuery.data.aadhaarDocDownloadUrl ? (
                  <a
                    href={detailQuery.data.aadhaarDocDownloadUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="text-xs font-medium text-blue-600 underline"
                  >
                    View Aadhaar KYC Doc
                  </a>
                ) : null}
              </div>
            ) : null}

            <div>
              <h2 className="mb-2 font-semibold text-slate-900">Seat &amp; Shift Allocations</h2>
              <div className="space-y-2">
                {detailQuery.data.allocations.map((a) => (
                  <div key={a.allocationId} className="rounded-lg border border-slate-200 p-2.5 text-xs">
                    <div className="flex justify-between font-medium">
                      <span>{a.seatCode} — {a.shiftName}</span>
                      <Badge variant={a.current ? "success" : "default"}>
                        {a.current ? "Current" : "History"}
                      </Badge>
                    </div>
                    <p className="mt-1 text-slate-500">
                      {formatDateShort(a.startDate)} to {formatDateShort(a.endDate)}
                    </p>
                  </div>
                ))}
              </div>
            </div>

            <div>
              <h2 className="mb-2 font-semibold text-slate-900">Payment History</h2>
              <div className="space-y-2">
                {detailQuery.data.payments.map((pay) => (
                  <div key={pay.paymentId} className="flex items-center justify-between rounded-lg border border-slate-200 p-2.5 text-xs">
                    <div>
                      <p className="font-semibold text-slate-900">
                        #{pay.receiptNumber} • {formatInr(pay.amountPaid)}
                      </p>
                      <p className="text-slate-500">
                        {pay.transactionType} ({pay.paymentMode}) • Due {formatInr(pay.feeDue)}
                      </p>
                    </div>
                    {pay.receiptPdfKey ? (
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={() => handleDownloadReceipt(detailQuery.data!.id, pay.paymentId)}
                      >
                        <Download className="h-3.5 w-3.5" />
                        PDF
                      </Button>
                    ) : null}
                  </div>
                ))}
              </div>
            </div>
          </div>
        ) : null}
      </NativeDialog>

      <RenewSubscriptionModal
        open={renewOpen}
        onClose={() => setRenewOpen(false)}
        studentId={selectedStudentId}
        studentName={detailQuery.data?.name}
        currentEndDate={detailQuery.data?.endDate}
      />

      <NativeDialog
        open={bulkOpen}
        onClose={() => setBulkOpen(false)}
        title="Bulk Student CSV Import"
        description="Headers: name,phone,gender,enrollment_type,seat_code,shift_name,start_date,end_date,total_fee,amount_paid,payment_mode"
        size="md"
      >
        <div className="space-y-4">
          <div>
            <Label htmlFor="bulk-csv-file">Select CSV File</Label>
            <Input
              id="bulk-csv-file"
              type="file"
              accept=".csv,text/csv"
              onChange={(e) => setBulkFile(e.target.files?.[0] ?? null)}
            />
          </div>
          <Button
            variant="primary"
            className="w-full"
            disabled={!bulkFile || bulkUploadMutation.isPending}
            onClick={() => bulkFile && bulkUploadMutation.mutate(bulkFile)}
          >
            {bulkUploadMutation.isPending ? "Uploading..." : "Start Background Import"}
          </Button>

          {bulkJobStatusQuery.data ? (
            <div className="rounded-lg bg-slate-50 p-3 text-xs space-y-1.5">
              <p>Status: <strong>{bulkJobStatusQuery.data.status}</strong></p>
              <p>
                Imported {bulkJobStatusQuery.data.importedRows} / {bulkJobStatusQuery.data.totalRows} • Failed:{" "}
                {bulkJobStatusQuery.data.failedRows}
              </p>
              {bulkJobStatusQuery.data.failedRows > 0 ? (
                <Button
                  size="sm"
                  variant="outline"
                  onClick={() =>
                    downloadWithAuth(
                      `/api/v1/students/bulk-import/${bulkJobStatusQuery.data!.id}/errors.csv`,
                      "import-errors.csv"
                    )
                  }
                >
                  Download Error CSV
                </Button>
              ) : null}
            </div>
          ) : null}
        </div>
      </NativeDialog>
    </div>
  );
}
