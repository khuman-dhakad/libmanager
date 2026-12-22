"use client";

import * as React from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { NativeDialog } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";
import { Input, Label, Select } from "@/components/ui/form-controls";
import { useToast } from "@/components/ui/toast";
import { apiFetch, ApiError } from "@/lib/api";
import type { PaymentMode } from "@/lib/types";
import { formatInr } from "@/lib/utils";

export function CollectDueModal({
  open,
  onClose,
  studentId,
  studentName,
  dueAmount,
}: {
  open: boolean;
  onClose: () => void;
  studentId: string | null;
  studentName?: string;
  dueAmount: number;
}) {
  const { notify } = useToast();
  const queryClient = useQueryClient();

  const [amountPaid, setAmountPaid] = React.useState(String(dueAmount));
  const [paymentMode, setPaymentMode] = React.useState<PaymentMode>("UPI");
  const [remarks, setRemarks] = React.useState("Due Clearance");
  const [sendWhatsAppReceipt, setSendWhatsAppReceipt] = React.useState(true);
  const [errorMsg, setErrorMsg] = React.useState<string | null>(null);

  React.useEffect(() => {
    if (!open) return;
    setAmountPaid(String(dueAmount));
    setPaymentMode("UPI");
    setRemarks("Due Clearance");
    setErrorMsg(null);
  }, [dueAmount, open]);

  const mutation = useMutation({
    mutationFn: () =>
      apiFetch(`/api/v1/students/${studentId}/collect-due`, {
        method: "POST",
        body: JSON.stringify({
          amountPaid: Number(amountPaid),
          paymentMode,
          remarks,
          sendWhatsAppReceipt,
          languageCode: "en",
        }),
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ["dashboard-overview"] });
      queryClient.invalidateQueries({ queryKey: ["students"] });
      queryClient.invalidateQueries({ queryKey: ["student-detail", studentId] });
      notify("Due payment recorded and receipt generated.");
      onClose();
    },
    onError: (err) => {
      setErrorMsg(err instanceof ApiError ? err.detail : "Failed to record payment");
    },
  });

  return (
    <NativeDialog
      open={open}
      onClose={onClose}
      title={`Collect Due${studentName ? `: ${studentName}` : ""}`}
      description={`Pending Balance: ${formatInr(dueAmount)}`}
      size="md"
    >
      <form
        onSubmit={(e) => {
          e.preventDefault();
          setErrorMsg(null);
          const amt = Number(amountPaid);
          if (!Number.isFinite(amt) || amt <= 0 || (dueAmount > 0 && amt > dueAmount)) {
            setErrorMsg(`Enter a valid amount between 1 and ${dueAmount}.`);
            return;
          }
          mutation.mutate();
        }}
        className="space-y-4"
      >
        {errorMsg ? (
          <div role="alert" className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-800">
            {errorMsg}
          </div>
        ) : null}

        <div>
          <Label htmlFor="due-amount">Amount Collected (INR)</Label>
          <Input
            id="due-amount"
            type="number"
            min="1"
            max={dueAmount}
            value={amountPaid}
            onChange={(e) => setAmountPaid(e.target.value)}
            required
            autoFocus
          />
        </div>
        <div>
          <Label htmlFor="due-mode">Payment Mode</Label>
          <Select
            id="due-mode"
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
          <Label htmlFor="due-remarks">Remarks</Label>
          <Input id="due-remarks" value={remarks} onChange={(e) => setRemarks(e.target.value)} />
        </div>

        <label className="flex items-center gap-2 text-sm text-slate-700 cursor-pointer">
          <input
            type="checkbox"
            checked={sendWhatsAppReceipt}
            onChange={(e) => setSendWhatsAppReceipt(e.target.checked)}
          />
          Send WhatsApp Receipt
        </label>

        <div className="flex justify-end gap-2 pt-2">
          <Button variant="outline" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" variant="primary" disabled={!studentId || mutation.isPending}>
            {mutation.isPending ? "Recording..." : "Collect Payment"}
          </Button>
        </div>
      </form>
    </NativeDialog>
  );
}
