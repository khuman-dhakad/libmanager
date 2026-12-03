import crypto from "node:crypto";
import { expect, test } from "@playwright/test";
import { generateIndianMobile, loginAsNewOwner, setupFloorSeatsAndShifts } from "./helpers";

const RAZORPAY_WEBHOOK_SECRET = process.env.RAZORPAY_WEBHOOK_SECRET ?? "dev_webhook_secret";
const API_BASE = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";

async function switchOrgPlanViaWebhook(
  page: import("@playwright/test").Page,
  planTier: "BASIC" | "MINI" | "PRO",
  billingCycle: "MONTHLY" | "YEARLY" = "MONTHLY"
) {
  const accessToken = await page.evaluate(() =>
    window.localStorage.getItem("libmanager_access_token")
  );
  const checkoutRes = await page.request.post(
    `${API_BASE}/api/v1/settings/subscription/checkout`,
    {
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      data: { planTier, billingCycle },
    }
  );
  expect(checkoutRes.ok()).toBe(true);
  const session = (await checkoutRes.json()) as { gatewayOrderId: string };

  const rawBody = JSON.stringify({
    event: "payment.captured",
    payload: {
      payment: {
        entity: {
          id: `pay_e2e_${Date.now()}`,
          order_id: session.gatewayOrderId,
        },
      },
    },
  });

  const sig = crypto
    .createHmac("sha256", RAZORPAY_WEBHOOK_SECRET)
    .update(rawBody)
    .digest("hex");

  const webhookRes = await page.request.post(`${API_BASE}/api/v1/webhooks/razorpay`, {
    headers: {
      "Content-Type": "application/json",
      "X-Razorpay-Signature": sig,
    },
    data: rawBody,
  });
  expect(webhookRes.ok()).toBe(true);
}

test.describe("WhatsApp Plan Gating, Quota Tracking & Financial Reports", () => {
  test("blocks BASIC WhatsApp dispatch with upgrade prompt; PRO dispatches, increments quota & updates reports", async ({
    page,
  }) => {
    await loginAsNewOwner(page, { libraryName: "Aryabhata Reading Center" });
    await setupFloorSeatsAndShifts(page, 10);

    // Admit Fixed Student with partial payment (₹800 paid, ₹400 due)
    await page.goto("/dashboard");
    await page.getByRole("button", { name: /Student/i }).first().click();
    await page.locator("#fixed-name").fill("Suresh Nair");
    await page.locator("#fixed-phone").fill(generateIndianMobile());
    const s1Val = await page.locator("#fixed-seat option", { hasText: "S-1 (" }).getAttribute("value");
    await page.locator("#fixed-seat").selectOption(s1Val!);
    await page.locator("#fixed-total").fill("1200");
    await page.locator("#fixed-paid").fill("800");
    await page.getByRole("button", { name: "Confirm Admission" }).click();
    await expect(page.getByText(/Fixed student admitted/i)).toBeVisible();

    // 1. Transition org to BASIC tier cleanly via signed Razorpay webhook
    await switchOrgPlanViaWebhook(page, "BASIC");

    // Verify Financial Revenue reports are locked on BASIC
    await page.goto("/dashboard/revenue");
    await expect(page.getByText(/require Mini or Pro Plan/i)).toBeVisible();

    // Verify BASIC plan blocks WhatsApp Utility dispatch with Upgrade prompt
    await page.goto("/dashboard/messages");
    await expect(page.getByText(/0 remaining \(0 \/ 0 used\)/i)).toBeVisible();
    const optionVal = await page
      .locator("#wa-student option", { hasText: "Suresh Nair" })
      .getAttribute("value");
    await page.locator("#wa-student").selectOption(optionVal!);
    await page.getByRole("button", { name: "Send Utility WhatsApp Message" }).click();
    await expect(page.getByRole("alert")).toContainText(/Upgrade Required/i);

    // 2. Upgrade org to PRO tier via signed Razorpay webhook
    await switchOrgPlanViaWebhook(page, "PRO");

    // Verify PRO dispatch succeeds and increments wa_monthly_used (0 -> 1)
    await page.goto("/dashboard/messages");
    await expect(page.getByText(/300 remaining \(0 \/ 300 used\)/i)).toBeVisible();
    const proStudentOption = await page
      .locator("#wa-student option", { hasText: "Suresh Nair" })
      .getAttribute("value");
    await page.locator("#wa-student").selectOption(proStudentOption!);
    await page.getByRole("button", { name: "Send Utility WhatsApp Message" }).click();
    await expect(page.getByText(/WhatsApp Utility template dispatched/i)).toBeVisible();
    await expect(page.getByText(/299 remaining \(1 \/ 300 used\)/i)).toBeVisible();

    // Verify Daily Collection Report & Monthly Revenue Analytics reflect ₹800 payment
    await page.goto("/dashboard/report");
    await expect(page.getByText("800").first()).toBeVisible();

    await page.goto("/dashboard/revenue");
    await expect(page.getByText("Current Month Revenue")).toBeVisible();
    await expect(page.getByText(/800/).first()).toBeVisible();
    await expect(page.getByText("Suresh Nair")).toBeVisible();
  });
});
