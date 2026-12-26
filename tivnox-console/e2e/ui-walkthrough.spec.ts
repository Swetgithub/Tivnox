import { createHmac } from "node:crypto";
import { mkdirSync } from "node:fs";
import path from "node:path";
import { expect, test } from "@playwright/test";

const password = "Playwright-Owner-12";
const adminEmail = "admin@tivnox.local";
const adminPassword = "Platform-Admin-12";
const adminSecret = "JBSWY3DPEHPK3PXP";
const outDir = path.resolve("..", "docs", "ui");
const phase = process.env.TIVNOX_UI_SHOTS ?? "after";

test("walk console pages and save screenshots", async ({ page }) => {
  mkdirSync(outDir, { recursive: true });
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto("/login");
  await expect(page.getByRole("button", { name: "Sign in" })).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-login.png`), fullPage: true });

  await page.goto("/forgot");
  await expect(page.getByRole("heading", { name: "Reset your password" })).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-forgot.png`), fullPage: true });

  await page.goto("/reset");
  await expect(page.getByRole("heading", { name: "Choose a new password" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Sign in" })).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-reset.png`), fullPage: true });

  await page.goto("/missing-page");
  await expect(page.getByRole("heading", { name: "This page is not here" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Go to sign in" })).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-404.png`), fullPage: true });

  await page.goto("/login");
  await page.getByLabel("Email").fill("owner@playwright.test");
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("button", { name: "Add station" })).toBeVisible({ timeout: 20_000 });
  await expect(page.getByRole("button", { name: "Open PS5-01" })).toBeVisible({ timeout: 20_000 });
  await expect(page.locator(".bento-tile").first()).toContainText(/[1-9]/);
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(outDir, `${phase}-stations.png`), fullPage: true });

  await page.getByRole("button", { name: "Add station" }).click();
  await expect(page.getByLabel("Pairing code")).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-add-station.png`), fullPage: true });
  await page.getByRole("button", { name: "Cancel" }).click();

  await page.goto("/staff");
  await expect(page.getByRole("heading", { name: "Staff", exact: true })).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-staff.png`), fullPage: true });

  await page.goto("/audit");
  await expect(page.getByRole("heading", { name: "Audit log" })).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-audit.png`), fullPage: true });

  await page.goto("/account");
  await expect(page.getByRole("heading", { name: "Account" })).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-account.png`), fullPage: true });

  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto("/");
  await expect(page.getByRole("button", { name: "Add station" })).toBeVisible({ timeout: 20_000 });
  await expect(page.getByRole("button", { name: "Open PS5-01" })).toBeVisible({ timeout: 20_000 });
  await expect(page.locator(".bento-tile").first()).toContainText(/[1-9]/);
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(outDir, `${phase}-stations-mobile.png`), fullPage: true });

  await page.setViewportSize({ width: 1280, height: 800 });
  await page.getByRole("button", { name: "Open PS5-01" }).click();
  await expect(page.getByRole("dialog")).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-station-detail.png`), fullPage: true });
  await page.getByRole("button", { name: "Close" }).click();

  await page.getByRole("button", { name: "owner@playwright.test" }).click();
  await page.getByRole("menuitem", { name: "Log out" }).click();
  await expect(page.getByRole("button", { name: "Sign in" })).toBeVisible();
  await page.getByLabel("Email").fill(adminEmail);
  await page.getByLabel("Password").fill(adminPassword);
  await page.getByRole("button", { name: "Sign in" }).click();
  const code = page.getByLabel("6-digit code");
  await expect(code.or(page.getByRole("heading", { name: "Parlors" }))).toBeVisible({ timeout: 20_000 });
  if (await code.isVisible()) {
    await code.fill(totpCode(adminSecret));
    await page.getByRole("button", { name: "Sign in" }).click();
  }
  await expect(page.getByRole("heading", { name: "Parlors" })).toBeVisible({ timeout: 20_000 });
  await page.screenshot({ path: path.join(outDir, `${phase}-platform.png`), fullPage: true });
  await page.getByRole("link", { name: "Admins" }).first().click();
  await expect(page.getByRole("heading", { name: "Admins" })).toBeVisible();
  await page.screenshot({ path: path.join(outDir, `${phase}-admins.png`), fullPage: true });
});

function totpCode(secret: string): string {
  const key = base32(secret);
  const counter = Math.floor(Date.now() / 1000 / 30);
  const buffer = Buffer.alloc(8);
  buffer.writeUInt32BE(Math.floor(counter / 0x100000000), 0);
  buffer.writeUInt32BE(counter & 0xffffffff, 4);
  const hmac = createHmac("sha1", key).update(buffer).digest();
  const offset = hmac[hmac.length - 1]! & 0xf;
  const binary = ((hmac[offset]! & 0x7f) << 24) | (hmac[offset + 1]! << 16) | (hmac[offset + 2]! << 8) | hmac[offset + 3]!;
  return String(binary % 1_000_000).padStart(6, "0");
}

function base32(value: string): Buffer {
  const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  let bits = "";
  for (const char of value.replace(/=+$/, "").toUpperCase()) {
    bits += alphabet.indexOf(char).toString(2).padStart(5, "0");
  }
  const bytes = [];
  for (let i = 0; i + 8 <= bits.length; i += 8) {
    bytes.push(parseInt(bits.slice(i, i + 8), 2));
  }
  return Buffer.from(bytes);
}
