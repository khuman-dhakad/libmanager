"use client";

import * as React from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { NativeDialog } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input, Label, Select } from "@/components/ui/form-controls";
import { useToast } from "@/components/ui/toast";
import { apiFetch, ApiError } from "@/lib/api";
import type { PaymentMode } from "@/lib/types";
import { addDaysIsoDate, todayIsoDate } from "@/lib/utils";

export function RenewSubscriptionModal({
  open,
  onClose,
  studentId,
  studentName,
  currentEndDate,
}: {
  open: boolean;
  onClose: () => void;
  studentId: string | null;
  studentName?: string;
  currentEndDate?: string | null;
}) {
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const defaultStart = currentEndDate ? addDaysIsoDate(currentEndDate, 1) : todayIsoDate();
  const [startDate, setStartDate] = React.useState(defaultStart);
  const [endDate, setEndDate] = React.useState(() => addDaysIsoDate(defaultStart, 30));
  const [totalFee, setTotalFee] = React.useState("1000");
  const [amountPaid, setAmountPaid] = React.useState("1000");
  const [paymentMode, setPaymentMode] = React.useState<PaymentMode>("UPI");
  const [sendWhatsAppReceipt, setSendWhatsAppReceipt] = React.useState(true);
  const [errorMsg, setErrorMsg] = React.useState<string | null>(null);

  React.useEffect(() => {
    if (!open) return;
    const start = currentEndDate ? addDaysIsoDate(currentEndDate, 1) : todayIsoDate();
    setStartDate(start);
    setEndDate(addDaysIsoDate(start, 30));
    setTotalFee("1000");
    setAmountPaid("1000");
    setPaymentMode("UPI");
    setErrorMsg(null);
  }, [currentEndDate, open]);

  const renewMutation = useMutation({
    mutationFn: () =>
      apiFetch(`/api/v1/students/${studentId}/renew`, {
        method: "POST",
        body: JSON.stringify({
          startDate,
          endDate,
          totalFee: Number(totalFee),
          amountPaid: Number(amountPaid),
          paymentMode,
          remarks: "Subscription Renewal",
          sendWhatsAppReceipt,
          languageCode: "en",
        }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["dashboard-overview"] });
      queryClient.invalidateQueries({ queryKey: ["students"] });
      queryClient.invalidateQueries({ queryKey: ["student-detail", studentId] });
      queryClient.invalidateQueries({ queryKey: ["seat-map"] });
      notify("Subscription renewed and receipt generated.");
      onClose();
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiError ? err.detail : "Renewal failed");
    },
  });

  return (
    <NativeDialog
      open={open}
      onClose={onClose}
      title={`Renew Subscription${studentName ? `: ${studentName}` : ""}`}
      size="md"
    >
      <form
        onSubmit={(e) => {
          e.preventDefault();
          setErrorMsg(null);
          if (endDate < startDate) {
            setErrorMsg("New end date must be on or after start date.");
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
          renewMutation.mutate();
        }}
        className="space-y-4"
      >
        {errorMsg ? (
          <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-800">
            {errorMsg}
          </div>
        ) : null}

        <div className="grid grid-cols-2 gap-3">
          <div>
            <Label htmlFor="renew-start">Start Date</Label>
            <Input
              id="renew-start"
              type="date"
              value={startDate}
              onChange={(e) => setStartDate(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="renew-end">New End Date</Label>
            <Input
              id="renew-end"
              type="date"
              value={endDate}
              onChange={(e) => setEndDate(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="renew-total">Total Fee (INR)</Label>
            <Input
              id="renew-total"
              type="number"
              min="0"
              value={totalFee}
              onChange={(e) => setTotalFee(e.target.value)}
              required
            />
          </div>
          <div>
            <Label htmlFor="renew-paid">Amount Paid (INR)</Label>
            <Input
              id="renew-paid"
              type="number"
              min="0"
              value={amountPaid}
              onChange={(e) => setAmountPaid(e.target.value)}
              required
            />
          </div>
        </div>

        <div>
          <Label htmlFor="renew-mode">Payment Mode</Label>
          <Select
            id="renew-mode"
            value={paymentMode}
            onChange={(e) => setPaymentMode(e.target.value as PaymentMode)}
          >
            <option value="UPI">UPI</option>
            <option value="CASH">Cash</option>
            <option value="BANK_TRANSFER">Bank Transfer</option>
            <option value="CARD">Card</option>
          </Select>
        </div>

        <label className="flex items-center gap-2 text-sm text-slate-700 cursor-pointer">
          <input
            type="checkbox"
            checked={sendWhatsAppReceipt}
            onChange={(e) => setSendWhatsAppReceipt(e.target.checked)}
          />
          Send WhatsApp Fee Receipt
        </label>

        <div className="flex justify-end gap-2 pt-2">
          <Button variant="outline" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" variant="primary" disabled={!studentId || renewMutation.isPending}>
            {renewMutation.isPending ? "Renewing..." : "Confirm Renewal"}
          </Button>
        </div>
      </form>
    </NativeDialog>
  );
}
