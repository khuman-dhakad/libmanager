import { expect, type Page } from "@playwright/test";

export const TEST_OTP = process.env.E2E_TEST_OTP ?? "123456";

export function generateIndianMobile(): string {
  const random8 = Math.floor(10_000_000 + Math.random() * 89_999_999);
  return `98${random8}`;
}

export async function loginAsNewOwner(
  page: Page,
  options: {
    phone?: string;
    ownerName?: string;
    libraryName?: string;
  } = {}
): Promise<{ phone: string; ownerName: string; libraryName: string }> {
  const phone = options.phone ?? generateIndianMobile();
  const ownerName = options.ownerName ?? "Raghavendra Rao";
  const libraryName = options.libraryName ?? `Sankalp Study Hall ${phone.slice(-4)}`;

  await page.goto("/login");
  await page.locator("#login-phone").fill(phone);
  await page.locator("#owner-name").fill(ownerName);
  await page.locator("#library-name").fill(libraryName);
  await page.getByRole("button", { name: "Send OTP" }).click();

  await expect(page.locator("#otp-input")).toBeVisible();
  await page.locator("#otp-input").fill(TEST_OTP);
  await page.getByRole("button", { name: /Verify/i }).click();

  await expect(page).toHaveURL(/\/dashboard/);
  return { phone, ownerName, libraryName };
}

export async function setupFloorSeatsAndShifts(
  page: Page,
  seatEndNumber = 20
): Promise<void> {
  await page.goto("/dashboard/profile?tab=library");

  await page.locator("#fl-name").fill("1st Floor Study Hall");
  await page.locator("#fl-prefix").fill("S");
  await page.getByRole("button", { name: "Add Floor" }).click();
  await expect(page.getByText(/Floor added/i)).toBeVisible();

  await page.locator("#blk-prefix").fill("S");
  await page.locator("#blk-start").fill("1");
  await page.locator("#blk-end").fill(String(seatEndNumber));
  await page.getByRole("button", { name: "Generate Seats" }).click();
  await expect(page.getByText(new RegExp(`Generated ${seatEndNumber} seats`, "i"))).toBeVisible();

  // Create Full Day Shift (06:00 - 22:00)
  await page.getByRole("button", { name: "Add Shift" }).click();
  await page.locator("#sh-name").fill("Full Day");
  await page.locator("#sh-start").fill("06:00");
  await page.locator("#sh-end").fill("22:00");
  await page.locator("#sh-fee").fill("1200");
  await page.getByRole("button", { name: "Create Shift" }).click();
  await expect(page.getByText("Full Day")).toBeVisible();
}
