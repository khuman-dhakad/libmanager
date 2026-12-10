"use client";

import Link from "next/link";
import { NativeDialog } from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";

export function UpgradePlanModal({
  open,
  onClose,
  featureTitle = "Multi-Branch & Unlimited Staff",
}: {
  open: boolean;
  onClose: () => void;
  featureTitle?: string;
}) {
  return (
    <NativeDialog
      open={open}
      onClose={onClose}
      title="Upgrade to Pro Plan"
      description={`${featureTitle} requires the Pro plan.`}
      size="md"
    >
      <div className="space-y-4">
        <p className="text-sm text-slate-600">
          Your current plan supports 1 branch and 1 admin login. Upgrade to <strong>Pro</strong>{" "}
          (starting at ₹349/mo for 1–50 seats) to unlock unlimited branches, staff operators, and
          automated WhatsApp pre-expiry reminders.
        </p>
        <div className="flex justify-end gap-2 pt-2">
          <Button variant="outline" onClick={onClose}>
            Close
          </Button>
          <Link
            href="/dashboard/settings#plans"
            onClick={onClose}
            className="inline-flex min-h-11 items-center rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
          >
            View Plans &amp; Upgrade
          </Link>
        </div>
      </div>
    </NativeDialog>
  );
}
