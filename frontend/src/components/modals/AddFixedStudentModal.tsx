"use client";

import * as React from "react";
import { useQuery, useMutation, useQueryClient } from "@tanstack/react-query";
import { NativeDialog } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input, Label, Select } from "@/components/ui/form-controls";
import { useToast } from "@/components/ui/toast";
import { apiFetch, ApiError } from "@/lib/api";
import type { Gender, PaymentMode, SeatDescriptor, Shift } from "@/lib/types";
import { addDaysIsoDate, formatInr, todayIsoDate } from "@/lib/utils";

interface AddFixedStudentModalProps {
  open: boolean;
  onClose: () => void;
  defaultSeatId?: string | null;
}

export function AddFixedStudentModal({
  open,
  onClose,
  defaultSeatId = null,
}: AddFixedStudentModalProps) {
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [name, setName] = React.useState("");
  const [phone, setPhone] = React.useState("");
  const [sameAsPhone, setSameAsPhone] = React.useState(true);
  const [whatsappPhone, setWhatsappPhone] = React.useState("");
  const [gender, setGender] = React.useState<Gender>("MALE");
  const [aadhaarNumber, setAadhaarNumber] = React.useState("");
  const [startDate, setStartDate] = React.useState(todayIsoDate);
  const [endDate, setEndDate] = React.useState(() => addDaysIsoDate(todayIsoDate(), 30));
  const [selectedShiftIds, setSelectedShiftIds] = React.useState<string[]>([]);
  const [seatId, setSeatId] = React.useState("");
  const [totalFee, setTotalFee] = React.useState("1000");
  const [amountPaid, setAmountPaid] = React.useState("1000");
  const [paymentMode, setPaymentMode] = React.useState<PaymentMode>("UPI");
  const [sendWhatsAppReceipt, setSendWhatsAppReceipt] = React.useState(true);
  const [languageCode, setLanguageCode] = React.useState<"en" | "hi">("en");
  const [errorMsg, setErrorMsg] = React.useState<string | null>(null);

  const shiftsQuery = useQuery({
    queryKey: ["settings-shifts"],
    queryFn: () => apiFetch<Shift[]>("/api/v1/settings/shifts"),
    enabled: open,
  });

  React.useEffect(() => {
    if (!open) return;
    setName("");
    setPhone("");
    setSameAsPhone(true);
    setWhatsappPhone("");
    setGender("MALE");
    setAadhaarNumber("");
    const today = todayIsoDate();
    setStartDate(today);
    setEndDate(addDaysIsoDate(today, 30));
    setSeatId(defaultSeatId ?? "");
    setPaymentMode("UPI");
    setErrorMsg(null);
  }, [open, defaultSeatId]);

  React.useEffect(() => {
    if (open && shiftsQuery.data && selectedShiftIds.length === 0) {
      const firstActive = shiftsQuery.data.find((s) => s.active);
      if (firstActive) {
        setSelectedShiftIds([firstActive.id]);
        setTotalFee(String(firstActive.defaultFee));
        setAmountPaid(String(firstActive.defaultFee));
      }
    }
  }, [open, shiftsQuery.data, selectedShiftIds.length]);

  const availableSeatsQuery = useQuery({
    queryKey: ["available-seats", startDate, endDate, selectedShiftIds.join(",")],
    queryFn: () => {
      const params = new URLSearchParams({
        startDate,
        endDate,
      });
      selectedShiftIds.forEach((id) => params.append("shiftIds", id));
      return apiFetch<SeatDescriptor[]>(`/api/v1/seats/available?${params.toString()}`);
    },
    enabled: open && selectedShiftIds.length > 0 && Boolean(startDate && endDate),
  });

  React.useEffect(() => {
    if (!open || !availableSeatsQuery.data || !seatId) return;
    const stillAvailable = availableSeatsQuery.data.some((s) => s.seatId === seatId);
    if (!stillAvailable) {
      setSeatId("");
    }
  }, [open, availableSeatsQuery.data, seatId]);

  const admitMutation = useMutation({
    mutationFn: () => {
      const cleanedPhone = phone.replace(/\D/g, "");
      const cleanedWa = sameAsPhone ? cleanedPhone : whatsappPhone.replace(/\D/g, "");
      const cleanedAadhaar = aadhaarNumber.replace(/\s+/g, "");
      return apiFetch("/api/v1/students/fixed", {
        method: "POST",
        body: JSON.stringify({
          name: name.trim(),
          phone: cleanedPhone,
          whatsappPhone: cleanedWa,
          gender,
          aadhaarNumber: cleanedAadhaar || null,
          seatId,
          shiftIds: selectedShiftIds,
          startDate,
          endDate,
          totalFee: Number(totalFee),
          amountPaid: Number(amountPaid),
          paymentMode,
          sendWhatsAppReceipt,
          languageCode,
        }),
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["dashboard-overview"] });
      queryClient.invalidateQueries({ queryKey: ["students"] });
      queryClient.invalidateQueries({ queryKey: ["seat-map"] });
      notify("Fixed student admitted and receipt generated.");
      onClose();
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiError ? err.detail : "Failed to admit student");
    },
  });

  const feeDue = Math.max(0, Number(totalFee || 0) - Number(amountPaid || 0));

  const toggleShift = (shift: Shift) => {
    const next = selectedShiftIds.includes(shift.id)
      ? selectedShiftIds.filter((id) => id !== shift.id)
      : [...selectedShiftIds, shift.id];
    setSelectedShiftIds(next);
    if (shiftsQuery.data) {
      const sumFee = shiftsQuery.data
        .filter((s) => next.includes(s.id))
        .reduce((acc, s) => acc + Number(s.defaultFee), 0);
      setTotalFee(String(sumFee));
      setAmountPaid(String(sumFee));
    }
  };

  return (
    <NativeDialog
      open={open}
      onClose={onClose}
      title="Add Fixed Seat Student"
      description="Assign clash-free shift(s), physical seat, fee payment, and WhatsApp PDF receipt."
      size="xl"
    >
      <form
        onSubmit={(e) => {
          e.preventDefault();
          setErrorMsg(null);
          if (!name.trim()) {
            setErrorMsg("Student full name is required.");
            return;
          }
          const cleanedPhone = phone.replace(/\D/g, "");
          if (!/^[6-9]\d{9}$/.test(cleanedPhone)) {
            setErrorMsg("Enter a valid 10-digit Indian mobile number.");
            return;
          }
          if (!sameAsPhone) {
            const cleanedWa = whatsappPhone.replace(/\D/g, "");
            if (!/^[6-9]\d{9}$/.test(cleanedWa)) {
              setErrorMsg("Enter a valid 10-digit WhatsApp number or enable Same as Phone.");
              return;
            }
          }
          const cleanedAadhaar = aadhaarNumber.replace(/\s+/g, "");
          if (cleanedAadhaar && !/^\d{12}$/.test(cleanedAadhaar)) {
            setErrorMsg("Aadhaar number must be exactly 12 digits.");
            return;
          }
          if (selectedShiftIds.length === 0) {
            setErrorMsg("Select at least one shift.");
            return;
          }
          if (endDate < startDate) {
            setErrorMsg("End date must be on or after the start date.");
            return;
          }
          const total = Number(totalFee);
          const paid = Number(amountPaid);
          if (!Number.isFinite(total) || total < 0) {
            setErrorMsg("Enter a valid total fee.");
            return;
          }
          if (!Number.isFinite(paid) || paid < 0 || paid > total) {
            setErrorMsg("Amount paid must be between 0 and total fee.");
            return;
          }
          admitMutation.mutate();
        }}
        className="space-y-4"
      >
        {errorMsg ? (
          <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-800">
            {errorMsg}
          </div>
        ) : null}

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <Label htmlFor="fixed-name">Full Name *</Label>
            <Input
              id="fixed-name"
              value={name}
              onChange={(e) => setName(e.target.value)}
              required
              autoFocus
            />
          </div>
          <div>
            <Label htmlFor="fixed-phone">Phone Number *</Label>
            <Input
              id="fixed-phone"
              type="tel"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              placeholder="9876543210"
              required
            />
          </div>
          <div>
            <div className="flex items-center justify-between">
              <Label htmlFor="fixed-wa">WhatsApp Number</Label>
              <label className="flex items-center gap-1.5 text-xs text-slate-600 cursor-pointer">
                <input
                  type="checkbox"
                  checked={sameAsPhone}
                  onChange={(e) => setSameAsPhone(e.target.checked)}
                />
                Same as Phone
              </label>
            </div>
            <Input
              id="fixed-wa"
              type="tel"
              disabled={sameAsPhone}
              value={sameAsPhone ? phone : whatsappPhone}
              onChange={(e) => setWhatsappPhone(e.target.value)}
            />
          </div>
          <div>
            <Label htmlFor="fixed-gender">Gender *</Label>
            <Select
              id="fixed-gender"
              value={gender}
              onChange={(e) => setGender(e.target.value as Gender)}
            >
              <option value="MALE">Male</option>
              <option value="FEMALE">Female</option>
              <option value="OTHER">Other</option>
            </Select>
          </div>
          <div>
            <Label htmlFor="fixed-start">Start Date *</Label>
            <Input
              id="fixed-start"
              type="date"
              value={startDate}
              onChange={(e) => setStartDate(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="fixed-end">End Date *</Label>
            <Input
              id="fixed-end"
              type="date"
              value={endDate}
              onChange={(e) => setEndDate(e.target.value)}
              required
            />
          </div>
        </div>

        <fieldset className="rounded-xl border border-slate-200 p-3.5">
          <legend className="px-1 text-sm font-medium text-slate-800">
            Select Shift(s) (Multi-Shift Clash-Checked)
          </legend>
          <div className="mt-1 grid gap-2 sm:grid-cols-2">
            {(shiftsQuery.data ?? [])
              .filter((s) => s.active)
              .map((shift) => {
                const checked = selectedShiftIds.includes(shift.id);
                return (
                  <label
                    key={shift.id}
                    className={`flex items-center justify-between rounded-lg border p-2.5 text-sm cursor-pointer ${
                      checked ? "border-blue-600 bg-blue-50" : "border-slate-200 hover:bg-slate-50"
                    }`}
                  >
                    <span className="flex items-center gap-2">
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => toggleShift(shift)}
                      />
                      <span className="font-medium text-slate-900">{shift.name}</span>
                      <span className="text-xs text-slate-500">
                        {shift.startTime.slice(0, 5)}–{shift.endTime.slice(0, 5)}
                      </span>
                    </span>
                    <span className="text-xs font-semibold text-slate-700">
                      {formatInr(shift.defaultFee)}
                    </span>
                  </label>
                );
              })}
          </div>
        </fieldset>

        <div className="grid gap-4 sm:grid-cols-2">
          <div>
            <Label htmlFor="fixed-seat">Clash-Free Available Seat *</Label>
            <Select
              id="fixed-seat"
              value={seatId}
              onChange={(e) => setSeatId(e.target.value)}
              required
            >
              <option value="">
                {availableSeatsQuery.isLoading
                  ? "Checking seat availability..."
                  : `Select from ${availableSeatsQuery.data?.length ?? 0} available seats`}
              </option>
              {(availableSeatsQuery.data ?? []).map((seat) => (
                <option key={seat.seatId} value={seat.seatId}>
                  {seat.seatCode} (Seat #{seat.seatNumber})
                </option>
              ))}
            </Select>
          </div>
          <div>
            <Label htmlFor="fixed-aadhaar">Aadhaar Number (Optional, AES-256 Encrypted)</Label>
            <Input
              id="fixed-aadhaar"
              inputMode="numeric"
              placeholder="12-digit Aadhaar"
              value={aadhaarNumber}
              onChange={(e) => setAadhaarNumber(e.target.value)}
            />
          </div>
          <div>
            <Label htmlFor="fixed-total">Total Fee (INR) *</Label>
            <Input
              id="fixed-total"
              type="number"
              min="0"
              step="1"
              value={totalFee}
              onChange={(e) => setTotalFee(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="fixed-paid">
              Amount Paid (Due: <span className="font-semibold text-amber-700">{formatInr(feeDue)}</span>)
            </Label>
            <Input
              id="fixed-paid"
              type="number"
              min="0"
              step="1"
              value={amountPaid}
              onChange={(e) => setAmountPaid(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="fixed-mode">Payment Mode *</Label>
            <Select
              id="fixed-mode"
              value={paymentMode}
              onChange={(e) => setPaymentMode(e.target.value as PaymentMode)}
            >
              <option value="UPI">UPI</option>
              <option value="CASH">Cash</option>
              <option value="BANK_TRANSFER">Bank Transfer</option>
              <option value="CARD">Card</option>
            </Select>
          </div>
          <div>
            <Label htmlFor="fixed-wa-lang">Receipt WhatsApp Language</Label>
            <Select
              id="fixed-wa-lang"
              value={languageCode}
              onChange={(e) => setLanguageCode(e.target.value as "en" | "hi")}
            >
              <option value="en">English</option>
              <option value="hi">हिन्दी (Hindi)</option>
            </Select>
          </div>
        </div>

        <label className="flex items-center gap-2 text-sm text-slate-700 cursor-pointer">
          <input
            type="checkbox"
            checked={sendWhatsAppReceipt}
            onChange={(e) => setSendWhatsAppReceipt(e.target.checked)}
          />
          Send PDF Fee Receipt to Student via WhatsApp (Mini/Pro Plans)
        </label>

        <div className="flex justify-end gap-2 border-t border-slate-200 pt-4">
          <Button variant="outline" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" variant="primary" disabled={admitMutation.isPending}>
            {admitMutation.isPending ? "Saving..." : "Confirm Admission"}
          </Button>
        </div>
      </form>
    </NativeDialog>
  );
}
