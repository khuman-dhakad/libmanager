"use client";

import * as React from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { NativeDialog } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input, Label, Select } from "@/components/ui/form-controls";
import { useToast } from "@/components/ui/toast";
import { apiFetch, ApiError } from "@/lib/api";
import type { Gender, PaymentMode } from "@/lib/types";
import { addDaysIsoDate, formatInr, todayIsoDate } from "@/lib/utils";

function formatAmPm(time24: string): string {
  const [hStr, mStr] = time24.split(":");
  const h = Number(hStr ?? 0);
  const m = Number(mStr ?? 0);
  const period = h >= 12 ? "PM" : "AM";
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return `${String(h12).padStart(2, "0")}:${String(m).padStart(2, "0")} ${period}`;
}

export function AddFloatingStudentModal({
  open,
  onClose,
}: {
  open: boolean;
  onClose: () => void;
}) {
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [name, setName] = React.useState("");
  const [phone, setPhone] = React.useState("");
  const [gender, setGender] = React.useState<Gender>("MALE");
  const [customStartTime, setCustomStartTime] = React.useState("08:00");
  const [customEndTime, setCustomEndTime] = React.useState("16:00");
  const [startDate, setStartDate] = React.useState(todayIsoDate);
  const [endDate, setEndDate] = React.useState(() => addDaysIsoDate(todayIsoDate(), 30));
  const [totalFee, setTotalFee] = React.useState("800");
  const [amountPaid, setAmountPaid] = React.useState("800");
  const [paymentMode, setPaymentMode] = React.useState<PaymentMode>("CASH");
  const [sendWhatsAppReceipt, setSendWhatsAppReceipt] = React.useState(true);
  const [errorMsg, setErrorMsg] = React.useState<string | null>(null);

  React.useEffect(() => {
    if (!open) return;
    setName("");
    setPhone("");
    setGender("MALE");
    setCustomStartTime("08:00");
    setCustomEndTime("16:00");
    const today = todayIsoDate();
    setStartDate(today);
    setEndDate(addDaysIsoDate(today, 30));
    setTotalFee("800");
    setAmountPaid("800");
    setPaymentMode("CASH");
    setSendWhatsAppReceipt(true);
    setErrorMsg(null);
  }, [open]);

  const admitMutation = useMutation({
    mutationFn: () =>
      apiFetch("/api/v1/students/floating", {
        method: "POST",
        body: JSON.stringify({
          name: name.trim(),
          phone: phone.replace(/\D/g, ""),
          whatsappPhone: phone.replace(/\D/g, ""),
          gender,
          customStartTime,
          customEndTime,
          startDate,
          endDate,
          totalFee: Number(totalFee),
          amountPaid: Number(amountPaid),
          paymentMode,
          sendWhatsAppReceipt,
          languageCode: "en",
        }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["dashboard-overview"] });
      queryClient.invalidateQueries({ queryKey: ["students"] });
      notify("Floating student enrolled successfully.");
      onClose();
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiError ? err.detail : "Failed to enroll floating student");
    },
  });

  const due = Math.max(0, Number(totalFee || 0) - Number(amountPaid || 0));

  return (
    <NativeDialog
      open={open}
      onClose={onClose}
      title="Add Floating Student"
      description="Enroll a student without a fixed physical seat using custom study hours."
      size="lg"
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
          if (customEndTime <= customStartTime) {
            setErrorMsg("End time must be after start time.");
            return;
          }
          if (endDate < startDate) {
            setErrorMsg("End date must be on or after start date.");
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
            <Label htmlFor="flt-name">Full Name *</Label>
            <Input id="flt-name" value={name} onChange={(e) => setName(e.target.value)} required autoFocus />
          </div>
          <div>
            <Label htmlFor="flt-phone">Phone Number *</Label>
            <Input
              id="flt-phone"
              type="tel"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="flt-gender">Gender *</Label>
            <Select
              id="flt-gender"
              value={gender}
              onChange={(e) => setGender(e.target.value as Gender)}
            >
              <option value="MALE">Male</option>
              <option value="FEMALE">Female</option>
              <option value="OTHER">Other</option>
            </Select>
          </div>
          <div className="grid grid-cols-2 gap-2">
            <div>
              <Label htmlFor="flt-start-time">Start ({formatAmPm(customStartTime)})</Label>
              <Input
                id="flt-start-time"
                type="time"
                value={customStartTime}
                onChange={(e) => setCustomStartTime(e.target.value)}
                required
              />
            </div>
            <div>
              <Label htmlFor="flt-end-time">End ({formatAmPm(customEndTime)})</Label>
              <Input
                id="flt-end-time"
                type="time"
                value={customEndTime}
                onChange={(e) => setCustomEndTime(e.target.value)}
                required
              />
            </div>
          </div>
          <div>
            <Label htmlFor="flt-start">Start Date *</Label>
            <Input
              id="flt-start"
              type="date"
              value={startDate}
              onChange={(e) => setStartDate(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="flt-end">End Date *</Label>
            <Input
              id="flt-end"
              type="date"
              value={endDate}
              onChange={(e) => setEndDate(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="flt-total">Total Fee *</Label>
            <Input
              id="flt-total"
              type="number"
              min="0"
              value={totalFee}
              onChange={(e) => setTotalFee(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="flt-paid">Amount Paid (Due: {formatInr(due)})</Label>
            <Input
              id="flt-paid"
              type="number"
              min="0"
              value={amountPaid}
              onChange={(e) => setAmountPaid(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="flt-mode">Payment Mode</Label>
            <Select
              id="flt-mode"
              value={paymentMode}
              onChange={(e) => setPaymentMode(e.target.value as PaymentMode)}
            >
              <option value="CASH">Cash</option>
              <option value="UPI">UPI</option>
              <option value="BANK_TRANSFER">Bank Transfer</option>
              <option value="CARD">Card</option>
            </Select>
          </div>
        </div>

        <label className="flex items-center gap-2 text-sm text-slate-700 cursor-pointer">
          <input
            type="checkbox"
            checked={sendWhatsAppReceipt}
            onChange={(e) => setSendWhatsAppReceipt(e.target.checked)}
          />
          Send WhatsApp PDF Receipt
        </label>

        <div className="flex justify-end gap-2 border-t border-slate-200 pt-4">
          <Button variant="outline" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" variant="primary" disabled={admitMutation.isPending}>
            {admitMutation.isPending ? "Enrolling..." : "Enroll Floating Student"}
          </Button>
        </div>
      </form>
    </NativeDialog>
  );
}
