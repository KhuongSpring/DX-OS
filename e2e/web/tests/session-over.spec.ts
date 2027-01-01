// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import { expect, test } from "@playwright/test";

// A test account made by e2e/api/kc.py (kc.ensure_user): ADMIN, no second factor, the project's test password.
const USER = process.env.E2E_USER ?? "ui_admin";
const PASSWORD = process.env.E2E_PASSWORD ?? "Test1234!";

test("a session that is over keeps the page, and the person goes on after signing in again", async ({ page }) => {
  await page.goto("/console");
  await page.locator("#username").fill(USER);
  await page.locator("#password").fill(PASSWORD);
  await page.locator("#kc-login").click();

  await page.getByRole("button", { name: "Tự viết" }).click();
  await page.locator(".monaco-editor").first().click();
  await page.keyboard.press("Control+Home");
  await page.keyboard.type("# my draft\n");

  // The token has expired and the server refuses to renew it.
  await page.evaluate(() => {
    for (const key of Object.keys(sessionStorage).filter((name) => name.startsWith("oidc.user:"))) {
      const user = JSON.parse(sessionStorage.getItem(key) ?? "{}");
      sessionStorage.setItem(key, JSON.stringify({ ...user, expires_at: 1 }));
    }
  });
  const renewal = "**/protocol/openid-connect/token";
  await page.route(renewal, (route) => route.fulfill({ status: 400, json: { error: "invalid_grant" } }));
  await page.getByRole("menuitem", { name: "Hộp việc" }).click();
  const over = page.getByRole("dialog", { name: "Phiên đăng nhập đã hết hạn" });
  await expect(over).toBeVisible();
  await page.unroute(renewal);

  // Keycloak still knows the person here, so its window answers and closes without a password.
  await over.getByRole("button", { name: "Đăng nhập lại" }).click();
  await expect(over).toHaveCount(0);
  await expect(page.getByRole("heading", { level: 1, name: "Hộp việc", exact: true })).toBeVisible();

  await page.getByRole("menuitem", { name: "Mô hình" }).click();
  await page.getByRole("button", { name: "Soạn tiếp" }).click();
  await expect(page.locator(".monaco-editor").first()).toContainText("my draft");
});
