import { expect, test } from "@playwright/test";
import { generateIndianMobile, loginAsNewOwner, setupFloorSeatsAndShifts } from "./helpers";

test.describe("Fixed Admission Clash Prevention, Floating Admission & Atomic Seat Shift", () => {
  test("prevents double-booking S-1, admits floating student, shifts S-1 -> S-2, and updates seat map", async ({
    page,
  }) => {
    await loginAsNewOwner(page, { libraryName: "Takshashila Study Hall" });
    await setupFloorSeatsAndShifts(page, 10);

    // Add a secondary Morning Shift (06:00-14:00) that overlaps Full Day (06:00-22:00)
    await page.goto("/dashboard/profile?tab=library");
    await page.getByRole("button", { name: "Add Shift" }).click();
    await page.locator("#sh-name").fill("Morning");
    await page.locator("#sh-start").fill("06:00");
    await page.locator("#sh-end").fill("14:00");
    await page.locator("#sh-fee").fill("700");
    await page.getByRole("button", { name: "Create Shift" }).click();
    await expect(page.getByText("Morning")).toBeVisible();

    await page.goto("/dashboard");

    // 1. Admit Fixed Student to S-1 on Full Day shift
    await page.getByRole("button", { name: /Student/i }).first().click();
    await page.locator("#fixed-name").fill("Aarav Sharma");
    await page.locator("#fixed-phone").fill(generateIndianMobile());
    const seatSelect = page.locator("#fixed-seat");
    await expect(seatSelect.locator("option", { hasText: "S-1 (" })).toHaveCount(1);
    const s1Value = await seatSelect.locator("option", { hasText: "S-1 (" }).getAttribute("value");
    expect(s1Value).toBeTruthy();
    await seatSelect.selectOption(s1Value!);
    await page.getByRole("button", { name: "Confirm Admission" }).click();
    await expect(page.getByText(/Fixed student admitted/i)).toBeVisible();

    // 2. Verify overlapping double-booking prevention (UI omits S-1 + API rejects 409 Conflict)
    await page.getByRole("button", { name: /Student/i }).first().click();
    await page.locator("fieldset label", { hasText: "Full Day" }).click();
    await page.locator("fieldset label", { hasText: "Morning" }).click();
    await expect(page.locator("#fixed-seat option", { hasText: "S-1 (" })).toHaveCount(0);
    await page.getByRole("button", { name: "Cancel" }).click();

    const accessToken = await page.evaluate(() => window.localStorage.getItem("libmanager_access_token"));
    const branchId = await page.evaluate(() => window.localStorage.getItem("libmanager_active_branch_id"));
    const apiBase = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";
    const shiftsRes = await page.request.get(`${apiBase}/api/v1/settings/shifts`, {
      headers: { Authorization: `Bearer ${accessToken}`, "X-Branch-Id": branchId ?? "" },
    });
    const shifts = (await shiftsRes.json()) as Array<{ id: string; name: string }>;
    const morningShift = shifts.find((s) => s.name === "Morning")!;

    const istOffsetMs = 5.5 * 3_600_000;
    const today = new Date(Date.now() + istOffsetMs).toISOString().slice(0, 10);
    const endDay = new Date(Date.now() + istOffsetMs + 30 * 86_400_000).toISOString().slice(0, 10);
    const clashResponse = await page.request.post(`${apiBase}/api/v1/students/fixed`, {
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "X-Branch-Id": branchId ?? "",
        "Content-Type": "application/json",
      },
      data: {
        name: "Overlap Probe",
        phone: generateIndianMobile(),
        gender: "MALE",
        seatId: s1Value,
        shiftIds: [morningShift.id],
        startDate: today,
        endDate: endDay,
        totalFee: 700,
        amountPaid: 700,
        paymentMode: "UPI",
        sendWhatsAppReceipt: false,
      },
    });
    expect(clashResponse.status()).toBe(409);

    // 3. Admit Floating Student
    await page.getByRole("button", { name: /Floating/i }).first().click();
    await page.locator("#flt-name").fill("Riya Verma");
    await page.locator("#flt-phone").fill(generateIndianMobile());
    await page.getByRole("button", { name: /Enroll Floating Student/i }).click();
    await expect(page.getByText(/Floating student enrolled/i)).toBeVisible();

    // 4. Atomic Shift Seat from S-1 -> S-2
    await page.getByRole("button", { name: /Shift Seat/i }).click();
    const studentSelect = page.locator("#shift-student");
    const aaravOption = await studentSelect
      .locator("option", { hasText: "Aarav Sharma" })
      .getAttribute("value");
    expect(aaravOption).toBeTruthy();
    await studentSelect.selectOption(aaravOption!);

    const targetSelect = page.locator("#shift-target-seat");
    const s2Option = await targetSelect.locator("option", { hasText: "S-2" }).getAttribute("value");
    expect(s2Option).toBeTruthy();
    await targetSelect.selectOption(s2Option!);
    await page.getByRole("button", { name: "Confirm Seat Shift" }).click();
    await expect(page.getByText(/Seat transferred atomically/i)).toBeVisible();

    // Verify S-2 is assigned in Student Detail & Report reflects admission activities
    const detailRes = await page.request.get(`${apiBase}/api/v1/students/${aaravOption}`, {
      headers: { Authorization: `Bearer ${accessToken}`, "X-Branch-Id": branchId ?? "" },
    });
    const detailJson = (await detailRes.json()) as {
      allocations: Array<{ seatCode: string; current: boolean }>;
    };
    expect(detailJson.allocations.some((a) => a.seatCode === "S-2" && a.current)).toBe(true);
    expect(detailJson.allocations.some((a) => a.seatCode === "S-1" && !a.current)).toBe(true);

    await page.goto("/dashboard/report");
    await expect(page.getByText(/Aarav Sharma/i).first()).toBeVisible();
  });
});
