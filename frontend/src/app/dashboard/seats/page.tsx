"use client";

import * as React from "react";
import { useQuery } from "@tanstack/react-query";
import { Card, CardContent, CardHeader } from "@/components/ui/card";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { NativeDialog } from "@/components/ui/dialog";
import { Input, Label, Select } from "@/components/ui/form-controls";
import { QueryErrorState } from "@/components/ui/query-error-state";
import { AddFixedStudentModal } from "@/components/modals/AddFixedStudentModal";
import { ShiftSeatModal } from "@/components/modals/ShiftSeatModal";
import { apiFetch } from "@/lib/api";
import type { SeatMapResponse, Shift } from "@/lib/types";
import { formatDateShort, todayIsoDate } from "@/lib/utils";

type SeatTile = SeatMapResponse["floors"][number]["seats"][number];

const STATUS_STYLE: Record<SeatTile["occupancyStatus"], string> = {
  AVAILABLE: "border-emerald-300 bg-emerald-50 text-emerald-900 hover:bg-emerald-100",
  PARTIAL_SHIFT: "border-blue-300 bg-blue-50 text-blue-900 hover:bg-blue-100",
  FULL_DAY: "border-slate-400 bg-slate-800 text-white hover:bg-slate-700",
  EXPIRING_SOON: "border-amber-400 bg-amber-50 text-amber-900 hover:bg-amber-100",
  EXPIRED: "border-red-300 bg-red-50 text-red-900 hover:bg-red-100",
  INACTIVE: "border-slate-200 bg-slate-100 text-slate-400",
};

export default function SeatsPage() {
  const [date, setDate] = React.useState(todayIsoDate);
  const [shiftFilter, setShiftFilter] = React.useState("");
  const [floorFilter, setFloorFilter] = React.useState("");
  const [search, setSearch] = React.useState("");
  const [selectedSeat, setSelectedSeat] = React.useState<SeatTile | null>(null);
  const [assignSeatId, setAssignSeatId] = React.useState<string | null>(null);
  const [shiftStudentId, setShiftStudentId] = React.useState<string | null>(null);

  const shiftsQuery = useQuery({
    queryKey: ["settings-shifts"],
    queryFn: () => apiFetch<Shift[]>("/api/v1/settings/shifts"),
  });

  const apiShiftParam =
    shiftFilter === "FULL_DAY" || shiftFilter === "MULTI_SHIFT" ? "" : shiftFilter;

  const seatMapQuery = useQuery({
    queryKey: ["seat-map", date, apiShiftParam],
    queryFn: () => {
      const p = new URLSearchParams({ date });
      if (apiShiftParam) p.set("shiftId", apiShiftParam);
      return apiFetch<SeatMapResponse>(`/api/v1/seats/map?${p.toString()}`);
    },
  });

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Interactive Floor &amp; Seat Map</h1>
          <p className="text-sm text-slate-600">
            Occupancy: {seatMapQuery.data?.occupiedSeatsCount ?? 0} /{" "}
            {seatMapQuery.data?.totalActiveSeats ?? 0} seats (
            {seatMapQuery.data?.occupancyPercentage ?? 0}%)
          </p>
        </div>
        <div className="flex flex-wrap gap-2 text-xs">
          <Badge variant="success">Available</Badge>
          <Badge variant="info">Partial Shift</Badge>
          <Badge variant="default">Full Day</Badge>
          <Badge variant="warning">Expiring Soon</Badge>
          <Badge variant="danger">Expired</Badge>
        </div>
      </div>

      <Card>
        <CardHeader>
          <div className="grid gap-3 sm:grid-cols-4">
            <div>
              <Label htmlFor="seat-date">Date</Label>
              <Input id="seat-date" type="date" value={date} onChange={(e) => setDate(e.target.value)} />
            </div>
            <div>
              <Label htmlFor="seat-floor">Floor</Label>
              <Select id="seat-floor" value={floorFilter} onChange={(e) => setFloorFilter(e.target.value)}>
                <option value="">All Floors</option>
                {(seatMapQuery.data?.floors ?? []).map((f) => (
                  <option key={f.floorId} value={f.floorId}>
                    {f.floorName} ({f.prefix})
                  </option>
                ))}
              </Select>
            </div>
            <div>
              <Label htmlFor="seat-shift">Shift Filter</Label>
              <Select id="seat-shift" value={shiftFilter} onChange={(e) => setShiftFilter(e.target.value)}>
                <option value="">All Shifts</option>
                <option value="FULL_DAY">Full Day Shift</option>
                <option value="MULTI_SHIFT">Multiple Shifts Booked</option>
                {(shiftsQuery.data ?? []).map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.name} ({s.startTime.slice(0, 5)}–{s.endTime.slice(0, 5)})
                  </option>
                ))}
              </Select>
            </div>
            <div>
              <Label htmlFor="seat-search">Seat / Student Search</Label>
              <Input
                id="seat-search"
                type="search"
                placeholder="S-12 or student name..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
            </div>
          </div>
        </CardHeader>

        <CardContent className="space-y-6">
          {seatMapQuery.isLoading ? (
            <p className="py-8 text-center text-sm text-slate-500">Loading seat map...</p>
          ) : seatMapQuery.isError ? (
            <QueryErrorState error={seatMapQuery.error} onRetry={() => void seatMapQuery.refetch()} />
          ) : (() => {
            const visibleFloors = (seatMapQuery.data?.floors ?? [])
              .filter((f) => !floorFilter || f.floorId === floorFilter)
              .map((floor) => {
                const filteredSeats = floor.seats.filter((seat) => {
                  if (shiftFilter === "FULL_DAY" && seat.occupancyStatus !== "FULL_DAY") return false;
                  if (shiftFilter === "MULTI_SHIFT" && seat.occupants.length < 2) return false;
                  if (!search.trim()) return true;
                  const q = search.trim().toLowerCase();
                  return (
                    seat.seatCode.toLowerCase().includes(q) ||
                    seat.occupants.some((o) => o.studentName.toLowerCase().includes(q))
                  );
                });
                return { floor, filteredSeats };
              })
              .filter(({ filteredSeats }) => filteredSeats.length > 0);

            if (visibleFloors.length === 0) {
              return (
                <div className="rounded-xl border border-slate-200 bg-slate-50 py-10 text-center">
                  <p className="text-sm text-slate-600">No seats match the current filter.</p>
                  {(floorFilter || shiftFilter || search) ? (
                    <Button
                      size="sm"
                      variant="outline"
                      className="mt-3"
                      onClick={() => {
                        setFloorFilter("");
                        setShiftFilter("");
                        setSearch("");
                      }}
                    >
                      Reset Filters
                    </Button>
                  ) : null}
                </div>
              );
            }

            return visibleFloors.map(({ floor, filteredSeats }) => (
              <section key={floor.floorId} className="space-y-3">
                <div className="flex items-center justify-between border-b border-slate-200 pb-2">
                  <h2 className="text-base font-semibold text-slate-900">
                    {floor.floorName} ({filteredSeats.length} seats)
                  </h2>
                </div>

                <div className="grid grid-cols-4 gap-2 sm:grid-cols-8 md:grid-cols-10 lg:grid-cols-12">
                  {filteredSeats.map((seat) => (
                      <button
                        key={seat.seatId}
                        type="button"
                        onClick={() => setSelectedSeat(seat)}
                        aria-label={
                          seat.occupants.length > 0
                            ? `Seat ${seat.seatCode}, ${seat.occupants.length} ${seat.occupants.length === 1 ? "shift" : "shifts"} booked`
                            : `Seat ${seat.seatCode}, Available`
                        }
                        title={
                          seat.occupants.length > 0
                            ? `${seat.seatCode}: ${seat.occupants.map((o) => `${o.studentName} (${o.shiftName})`).join(", ")}`
                            : `${seat.seatCode}: Available`
                        }
                        className={`flex min-h-14 flex-col items-center justify-center rounded-lg border p-1.5 text-center transition-colors cursor-pointer ${
                          STATUS_STYLE[seat.occupancyStatus]
                        }`}
                      >
                        <span className="text-xs font-bold">{seat.seatCode}</span>
                        <span className="mt-0.5 text-[10px] leading-tight opacity-80">
                          {seat.occupants.length > 0
                            ? `${seat.occupants.length} ${seat.occupants.length === 1 ? "shift" : "shifts"}`
                            : "Free"}
                        </span>
                      </button>
                  ))}
                </div>
              </section>
            ));
          })()}
        </CardContent>
      </Card>

      <NativeDialog
        open={Boolean(selectedSeat)}
        onClose={() => setSelectedSeat(null)}
        title={`Seat ${selectedSeat?.seatCode ?? ""}`}
        description={`Status: ${selectedSeat?.occupancyStatus ?? ""}`}
        size="drawer"
      >
        {selectedSeat ? (
          <div className="space-y-4">
            <div className="flex justify-end">
              <Button
                variant="primary"
                onClick={() => {
                  const sid = selectedSeat.seatId;
                  setSelectedSeat(null);
                  setAssignSeatId(sid);
                }}
              >
                Assign New Student to {selectedSeat.seatCode}
              </Button>
            </div>

            {selectedSeat.occupants.length === 0 ? (
              <p className="rounded-lg bg-emerald-50 p-4 text-sm text-emerald-800">
                This seat is completely vacant for {date}.
              </p>
            ) : (
              selectedSeat.occupants.map((occ) => (
                <div key={occ.allocationId} className="rounded-xl border border-slate-200 p-3.5 text-sm">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="font-semibold text-slate-900">
                        {occ.studentName} ({occ.memberCode})
                      </p>
                      <p className="text-xs text-slate-600">
                        {occ.shiftName} • {occ.startTime?.slice(0, 5)}–{occ.endTime?.slice(0, 5)}
                      </p>
                      <p className="mt-1 text-xs text-slate-500">
                        Valid until {formatDateShort(occ.endDate)}
                      </p>
                    </div>
                    <Button
                      size="sm"
                      variant="outline"
                      onClick={() => {
                        setSelectedSeat(null);
                        setShiftStudentId(occ.studentId);
                      }}
                    >
                      Shift Seat
                    </Button>
                  </div>
                </div>
              ))
            )}
          </div>
        ) : null}
      </NativeDialog>

      <AddFixedStudentModal
        open={Boolean(assignSeatId)}
        onClose={() => setAssignSeatId(null)}
        defaultSeatId={assignSeatId}
      />

      <ShiftSeatModal
        open={Boolean(shiftStudentId)}
        onClose={() => setShiftStudentId(null)}
        initialStudentId={shiftStudentId}
      />
    </div>
  );
}
