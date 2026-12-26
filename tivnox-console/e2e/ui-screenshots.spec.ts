import { mkdirSync } from "node:fs";
import path from "node:path";
import { expect, test } from "@playwright/test";

const password = "Playwright-Owner-12";
const outDir = path.resolve("..", "docs", "ui");
const phase = process.env.TIVNOX_UI_SHOTS ?? "after";

test("save console screenshots", async ({ page }) => {
  mkdirSync(outDir, { recursive: true });
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto("/login");
  await expect(page.getByRole("button", { name: "Sign in" })).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-login.png`), fullPage: true });

  await page.getByLabel("Email").fill("owner@playwright.test");
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("button", { name: "Add station" })).toBeVisible({ timeout: 20_000 });
  await expect(page.getByRole("button", { name: "Open PS5-01" })).toBeVisible({ timeout: 20_000 });
  await expect(page.locator(".bento-tile").first()).toContainText(/[1-9]/);
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(outDir, `${phase}-stations.png`), fullPage: true });

  await page.setViewportSize({ width: 390, height: 844 });
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(outDir, `${phase}-stations-mobile.png`), fullPage: true });
});
