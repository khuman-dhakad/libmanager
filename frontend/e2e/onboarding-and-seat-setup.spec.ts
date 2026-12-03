import { expect, test } from "@playwright/test";
import { loginAsNewOwner, setupFloorSeatsAndShifts } from "./helpers";

test.describe("Owner Onboarding & Seat-Bracket Provisioning", () => {
  test("creates 30-day Pro trial org, adds floor S-1..S-20 + Full Day shift, and scales seat bracket", async ({
    page,
  }) => {
    await loginAsNewOwner(page, {
      ownerName: "Vikramaditya Joshi",
      libraryName: "Nalanda Reading Library",
    });

    // Verify 30-day Pro trial active on Settings
    await page.goto("/dashboard/settings");
    await expect(page.getByText("TRIAL", { exact: true })).toBeVisible();
    await expect(page.getByText(/TRIALING/i)).toBeVisible();
    await expect(page.getByText(/1–50 seats/i)).toBeVisible();

    // Create 1st Floor, S-1..S-20, and Full Day shift
    await setupFloorSeatsAndShifts(page, 20);

    // Overview KPI reflects 20 Total Seats
    await page.goto("/dashboard");
    await expect(page.getByText("Total Seats")).toBeVisible();
    await expect(page.getByText("20", { exact: true }).first()).toBeVisible();

    // Expand library capacity across the 51+ threshold (S-21..S-55 => 55 seats => SEATS_51_100)
    await page.goto("/dashboard/profile?tab=library");
    await page.locator("#blk-prefix").fill("S");
    await page.locator("#blk-start").fill("21");
    await page.locator("#blk-end").fill("55");
    await page.getByRole("button", { name: "Generate Seats" }).click();
    await expect(page.getByText(/SEATS 51_100 bracket updated/i)).toBeVisible();

    // Settings reflects updated 51–100 Seat Bracket
    await page.goto("/dashboard/settings");
    await expect(page.getByText(/51–100 seats/i)).toBeVisible();
  });
});
