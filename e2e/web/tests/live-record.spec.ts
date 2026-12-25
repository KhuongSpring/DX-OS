// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { execFileSync } from "node:child_process";
import path from "node:path";
import { expect, type Page, test } from "@playwright/test";

const PASSWORD = process.env.E2E_PASSWORD ?? "Test1234!";
const HELPER = path.resolve(__dirname, "../helpers/case.py");

function helper(...args: string[]) {
  return execFileSync("python3", [HELPER, ...args], { encoding: "utf-8" });
}

// Files a request that waits for an accountant and a director, and opens its page as the director.
async function openAsDirector(page: Page, title: string): Promise<number> {
  const record: number = JSON.parse(helper("pair", title).trim().split("\n").pop()!).id;
  await page.goto(`/pair-request/${record}/show`);
  await page.locator("#username").fill("dir1");
  await page.locator("#password").fill(PASSWORD);
  await page.locator("#kc-login").click();
  await expect(page.getByText("Tạo hồ sơ", { exact: true })).toBeVisible();
  return record;
}

// One of two agreements adds a line to the history and leaves the version of the record as it was.
test("the open page of a record shows an agreement someone else gives", async ({ page }) => {
  const record = await openAsDirector(page, "Live agreement");
  await expect(page.getByText("Kế toán: đang chờ")).toBeVisible();

  helper("agree", String(record));

  await expect(page.getByText(/^Kế toán: .+ đã đồng ý/)).toBeVisible();
  await expect(page.getByText("Đồng ý", { exact: true })).toBeVisible();
});

test("a read that fails for a while keeps the page and the note being typed", async ({ page }) => {
  const record = await openAsDirector(page, "Failed read");
  await page.getByRole("button", { name: "Từ chối" }).click();
  await page.getByLabel("Ghi chú").fill("Thiếu báo giá");
  let failing = true;
  await page.route(`**/api/v1/data/pair/request/${record}`, (route) => (failing ? route.fulfill({ status: 429 }) : route.fallback()));

  helper("agree", String(record));

  await expect(page.getByText(/^Chưa đọc lại được hồ sơ/)).toBeVisible();
  await expect(page.getByLabel("Ghi chú")).toHaveValue("Thiếu báo giá");
  failing = false;
  await page.getByRole("button", { name: "Hủy" }).click();
  await page.getByRole("alert").getByRole("button", { name: "Thử lại" }).click();
  await expect(page.getByText(/^Chưa đọc lại được hồ sơ/)).toBeHidden();
  await page.getByRole("button", { name: "Từ chối" }).click();
  await expect(page.getByLabel("Ghi chú")).toHaveValue("Thiếu báo giá");
});
