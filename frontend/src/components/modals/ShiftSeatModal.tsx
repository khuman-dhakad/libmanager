"use client";

import * as React from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { NativeDialog } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input, Label, Select } from "@/components/ui/form-controls";
import { useToast } from "@/components/ui/toast";
import { apiFetch, ApiError } from "@/lib/api";
import type { CursorPage, SeatDescriptor, Shift, StudentDetail, StudentSummaryItem } from "@/lib/types";
import { todayIsoDate } from "@/lib/utils";

export function ShiftSeatModal({
  open,
  onClose,
  initialStudentId = null,
}: {
  open: boolean;
  onClose: () => void;
  initialStudentId?: string | null;
}) {
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [searchTerm, setSearchTerm] = React.useState("");
  const [selectedStudentId, setSelectedStudentId] = React.useState<string>("");
  const [targetShiftIds, setTargetShiftIds] = React.useState<string[]>([]);
  const [targetSeatId, setTargetSeatId] = React.useState("");
  const [errorMsg, setErrorMsg] = React.useState<string | null>(null);

  React.useEffect(() => {
    if (!open) return;
    setSearchTerm("");
    setSelectedStudentId(initialStudentId ?? "");
    setTargetShiftIds([]);
    setTargetSeatId("");
    setErrorMsg(null);
  }, [open, initialStudentId]);

  const studentsQuery = useQuery({
    queryKey: ["shift-seat-search", searchTerm],
    queryFn: () =>
      apiFetch<CursorPage<StudentSummaryItem>>(
        `/api/v1/students?q=${encodeURIComponent(searchTerm)}&limit=15`
      ),
    enabled: open,
  });

  const detailQuery = useQuery({
    queryKey: ["student-detail", selectedStudentId],
    queryFn: () => apiFetch<StudentDetail>(`/api/v1/students/${selectedStudentId}`),
    enabled: open && Boolean(selectedStudentId),
  });

  const shiftsQuery = useQuery({
    queryKey: ["settings-shifts"],
    queryFn: () => apiFetch<Shift[]>("/api/v1/settings/shifts"),
    enabled: open,
  });

  const activeAlloc = detailQuery.data?.allocations.find((a) => a.current);
  const startDate = activeAlloc?.startDate ?? todayIsoDate();
  const endDate = activeAlloc?.endDate ?? detailQuery.data?.endDate ?? todayIsoDate();

  React.useEffect(() => {
    if (detailQuery.data && targetShiftIds.length === 0) {
      const currentShiftIds = detailQuery.data.allocations
        .filter((a) => a.current && a.shiftId)
        .map((a) => a.shiftId as string);
      if (currentShiftIds.length > 0) {
        setTargetShiftIds(currentShiftIds);
      }
    }
  }, [detailQuery.data, targetShiftIds.length]);

  const availableSeatsQuery = useQuery({
    queryKey: ["shift-available-seats", startDate, endDate, targetShiftIds.join(","), activeAlloc?.allocationId],
    queryFn: () => {
      const params = new URLSearchParams({ startDate, endDate });
      targetShiftIds.forEach((id) => params.append("shiftIds", id));
      if (activeAlloc?.allocationId) {
        params.set("excludeAllocationId", activeAlloc.allocationId);
      }
      return apiFetch<SeatDescriptor[]>(`/api/v1/seats/available?${params.toString()}`);
    },
    enabled: open && Boolean(selectedStudentId) && targetShiftIds.length > 0,
  });

  React.useEffect(() => {
    if (!open || !availableSeatsQuery.data || !targetSeatId) return;
    if (!availableSeatsQuery.data.some((s) => s.seatId === targetSeatId)) {
      setTargetSeatId("");
    }
  }, [open, availableSeatsQuery.data, targetSeatId]);

  const shiftMutation = useMutation({
    mutationFn: () =>
      apiFetch(`/api/v1/students/${selectedStudentId}/shift-seat`, {
        method: "POST",
        body: JSON.stringify({
          targetSeatId,
          targetShiftIds,
          startDate,
          endDate,
        }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["dashboard-overview"] });
      queryClient.invalidateQueries({ queryKey: ["students"] });
      queryClient.invalidateQueries({ queryKey: ["student-detail", selectedStudentId] });
      queryClient.invalidateQueries({ queryKey: ["seat-map"] });
      notify("Seat transferred atomically.");
      onClose();
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiError ? err.detail : "Seat transfer failed");
    },
  });

  return (
    <NativeDialog
      open={open}
      onClose={onClose}
      title="Shift Student Seat"
      description="Atomically move an active student to another clash-free seat or shift combination."
      size="lg"
    >
      <form
        onSubmit={(e) => {
          e.preventDefault();
          setErrorMsg(null);
          if (!selectedStudentId) {
            setErrorMsg("Select a student to transfer.");
            return;
          }
          if (targetShiftIds.length === 0) {
            setErrorMsg("Select at least one target shift.");
            return;
          }
          if (!targetSeatId) {
            setErrorMsg("Select an available target seat.");
            return;
          }
          shiftMutation.mutate();
        }}
        className="space-y-4"
      >
        {errorMsg ? (
          <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-800">
            {errorMsg}
          </div>
        ) : null}

        <div>
          <Label htmlFor="shift-search">Search Active Student</Label>
          <Input
            id="shift-search"
            type="search"
            placeholder="Name, phone, member ID, or current seat..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            autoFocus
          />
        </div>

        <div>
          <Label htmlFor="shift-student">Select Student *</Label>
          <Select
            id="shift-student"
            value={selectedStudentId}
            onChange={(e) => {
              setSelectedStudentId(e.target.value);
              setTargetShiftIds([]);
              setTargetSeatId("");
            }}
            required
          >
            <option value="">Choose student...</option>
            {(studentsQuery.data?.items ?? []).map((st) => (
              <option key={st.id} value={st.id}>
                {st.name} ({st.memberCode}) — Current: {st.seatCode} {st.shiftSummary}
              </option>
            ))}
          </Select>
        </div>

        {detailQuery.data ? (
          <div className="rounded-lg bg-slate-50 p-3 text-xs text-slate-700">
            <span className="font-semibold">Current Assignment: </span>
            {detailQuery.data.allocations
              .filter((a) => a.current)
              .map((a) => `${a.seatCode} (${a.shiftName})`)
              .join(", ") || "None"}
          </div>
        ) : null}

        <fieldset className="rounded-xl border border-slate-200 p-3">
          <legend className="px-1 text-sm font-medium text-slate-800">Target Shift(s)</legend>
          <div className="mt-1 grid gap-2 sm:grid-cols-2">
            {(shiftsQuery.data ?? [])
              .filter((s) => s.active)
              .map((s) => (
                <label key={s.id} className="flex items-center gap-2 text-sm cursor-pointer">
                  <input
                    type="checkbox"
                    checked={targetShiftIds.includes(s.id)}
                    onChange={() =>
                      setTargetShiftIds((prev) =>
                        prev.includes(s.id) ? prev.filter((id) => id !== s.id) : [...prev, s.id]
                      )
                    }
                  />
                  <span>
                    {s.name} ({s.startTime.slice(0, 5)}–{s.endTime.slice(0, 5)})
                  </span>
                </label>
              ))}
          </div>
        </fieldset>

        <div>
          <Label htmlFor="shift-target-seat">Target Available Seat *</Label>
          <Select
            id="shift-target-seat"
            value={targetSeatId}
            onChange={(e) => setTargetSeatId(e.target.value)}
            required
          >
            <option value="">
              {availableSeatsQuery.isLoading
                ? "Finding clash-free seats..."
                : `Select target seat (${availableSeatsQuery.data?.length ?? 0} available)`}
            </option>
            {(availableSeatsQuery.data ?? []).map((s) => (
              <option key={s.seatId} value={s.seatId}>
                {s.seatCode}
              </option>
            ))}
          </Select>
        </div>

        <div className="flex justify-end gap-2 border-t border-slate-200 pt-4">
          <Button variant="outline" onClick={onClose}>
            Cancel
          </Button>
          <Button
            type="submit"
            variant="primary"
            disabled={!selectedStudentId || !targetSeatId || shiftMutation.isPending}
          >
            {shiftMutation.isPending ? "Shifting..." : "Confirm Seat Shift"}
          </Button>
        </div>
      </form>
    </NativeDialog>
  );
}
