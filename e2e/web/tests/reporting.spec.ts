// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { execFileSync } from "node:child_process";
import path from "node:path";
import { expect, test, type Page } from "@playwright/test";

const PASSWORD = process.env.E2E_PASSWORD ?? "Test1234!";
const HELPER = path.resolve(__dirname, "../helpers/case.py");
const BOARD = { name: "Bảng theo trạng thái" } as const;
const WHOLE = /^Xem cả (\d+) hồ sơ$/;

// The student has filed more requests than a column shows, then the officer opens the list of requests.
async function officerOpens(page: Page, address: string) {
  execFileSync("python3", [HELPER, "fill", "12"], { encoding: "utf-8" });
  await page.goto(address);
  await page.locator("#username").fill("off1");
  await page.locator("#password").fill(PASSWORD);
  await page.locator("#kc-login").click();
}

test("the board lays the records out by state, shows ten cards a column and opens the whole list of a state", async ({ page }) => {
  await officerOpens(page, "/onestop-request");
  await page.getByRole("button", BOARD).click();

  const whole = page.getByRole("button", { name: WHOLE }).first();
  await expect(whole).toBeVisible();
  const total = Number((await whole.textContent())!.match(WHOLE)![1]);
  expect(total).toBeGreaterThan(10);
  const column = whole.locator("xpath=../..");
  await expect(column.getByRole("link")).toHaveCount(10);
  await expect(column.getByText(String(total), { exact: true })).toBeVisible();

  await expect(page.getByRole("button", { name: "Cột" })).toHaveCount(0);
  await expect(page.getByRole("button", { name: "Xuất CSV" })).toHaveCount(0);
  await page.reload();
  await expect(page.getByRole("button", { name: WHOLE }).first()).toBeVisible();

  await column.getByRole("link").first().click();
  await expect(page).toHaveURL(/\/onestop-request\/\d+\/show/);
  await page.goBack();

  await page.getByRole("button", { name: WHOLE }).first().click();
  await expect(page.getByRole("button", { name: "Cột" })).toBeVisible();
  await expect(page.getByText(`1-10 trên ${total}`)).toBeVisible();
});

test("the statistics page shows the mean time in each state and marks the longest wait", async ({ page }) => {
  await officerOpens(page, "/stats/onestop-request");
  await expect(page.getByText("Thời gian trung bình ở từng trạng thái")).toBeVisible();
  await expect(page.getByText("Chờ lâu nhất")).toBeVisible();
  await expect(page.getByText(/Lượt lâu nhất .* · \d+ lượt/).first()).toBeVisible();
});
