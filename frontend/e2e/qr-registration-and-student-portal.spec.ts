import { expect, test } from "@playwright/test";
import {
  TEST_OTP,
  generateIndianMobile,
  loginAsNewOwner,
  setupFloorSeatsAndShifts,
} from "./helpers";

test.describe("QR Self-Registration -> Owner Approval -> Student PWA Check-In", () => {
  test("completes full QR onboarding and student portal attendance lifecycle", async ({
    page,
    browser,
  }) => {
    await loginAsNewOwner(page, { libraryName: "Kautilya Reading Lounge" });
    await setupFloorSeatsAndShifts(page, 10);

    // Grab public QR registration link slug
    await page.goto("/dashboard/profile?tab=branch");
    const joinPath = (await page.locator("code", { hasText: "/join/" }).first().textContent())?.trim();
    expect(joinPath).toMatch(/^\/join\//);

    // Separate anonymous student browser context scans QR /join/[slug]
    const studentPhone = generateIndianMobile();
    const studentContext = await browser.newContext();
    try {
      const studentPage = await studentContext.newPage();

      await studentPage.goto(joinPath!);
      await studentPage.locator("#qr-name").fill("Karan Malhotra");
      await studentPage.locator("#qr-phone").fill(studentPhone);
      const termsCheckbox = studentPage.getByLabel(/I agree to abide/i);
      if (await termsCheckbox.count()) {
        await termsCheckbox.check();
      }
      await studentPage.getByRole("button", { name: "Submit Admission Request" }).click();
      await expect(studentPage.getByRole("heading", { name: "Registration Submitted" })).toBeVisible();

      // Owner approves pending QR student and assigns seat S-1
      await page.goto("/dashboard");
      await expect(page.getByText("Karan Malhotra")).toBeVisible();
      await page.getByRole("button", { name: /^Approve$/i }).first().click();

      await page.locator("dialog fieldset label", { hasText: "Full Day" }).click();
      await expect(page.locator("#approve-seat")).toBeVisible();
      const s1Val = await page.locator("#approve-seat option", { hasText: "S-1" }).getAttribute("value");
      expect(s1Val).toBeTruthy();
      await page.locator("#approve-seat").selectOption(s1Val!);
      await page.getByRole("button", { name: "Approve & Assign Seat" }).click();
      await expect(page.getByText(/Student approved and seat assigned/i)).toBeVisible();

      // Owner grabs today's desk attendance QR token
      await page.goto("/dashboard/attendance");
      await page.getByRole("button", { name: /Today's QR Token/i }).click();
      const tokenEl = page.locator("dialog p.font-mono");
      await expect(tokenEl).not.toHaveText("Loading...");
      const tokenText = (await tokenEl.textContent())?.trim();
      expect(tokenText).toBeTruthy();

      // Student signs into /student PWA via SMS OTP and checks in with QR token
      await studentPage.goto("/student");
      await studentPage.locator("#login-phone").fill(studentPhone);
      await studentPage.getByRole("button", { name: "Send OTP" }).click();
      await expect(studentPage.locator("#otp-input")).toBeVisible();
      await studentPage.locator("#otp-input").fill(TEST_OTP);
      await studentPage.getByRole("button", { name: /Verify/i }).click();

      await expect(studentPage.getByText("Karan Malhotra")).toBeVisible();
      await expect(studentPage.getByText("S-1")).toBeVisible();

      await studentPage.locator("#qr-token-input").fill(tokenText!);
      await studentPage.getByRole("button", { name: "Check In Now" }).click();
      await expect(studentPage.getByText(/Marked present at/i)).toBeVisible();
    } finally {
      await studentContext.close();
    }
  });
});
