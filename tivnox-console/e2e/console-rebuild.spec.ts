import { createHmac } from "node:crypto";
import { expect, test } from "@playwright/test";

const adminEmail = "admin@tivnox.local";
const adminPassword = "Platform-Admin-12";
const adminSecret = "JBSWY3DPEHPK3PXP";
const ownerPassword = "Playwright-Owner-12";

test("login page uses the sign-in subtitle", async ({ page }) => {
  await page.goto("/login");
  await expect(page.getByText("Sign in to manage your parlor.")).toBeVisible();
  await expect(page.getByText("3. Name the station. It stays paired after a power cut.")).toHaveCount(0);
  await page.getByRole("button", { name: "Show password" }).click();
  await expect(page.getByLabel("Password")).toHaveAttribute("type", "text");
});

test("unknown routes are not a dead end", async ({ page }) => {
  await page.goto("/this-page-is-missing");
  await expect(page.getByRole("heading", { name: "This page is not here" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Go to sign in" })).toBeVisible();
  await page.goto("/reset");
  await expect(page.getByRole("link", { name: "Sign in" })).toBeVisible();
});

test("reduced motion turns off the login beam", async ({ page }) => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  await page.goto("/login");
  await expect(page.getByRole("button", { name: "Sign in" })).toBeVisible();
  await expect(page.locator(".fx-beam")).toHaveCount(0);
});

test("super admin signs in with a code, creates an admin, and the owner must change password", async ({ page }) => {
  const stamp = Date.now();
  const email = `direct-${stamp}@playwright.test`;
  const parlor = `Direct Parlor ${stamp}`;
  const temp = "Temporary-Owner-12";
  const next = "Changed-Owner-12";
  await page.goto("/login");
  await page.getByLabel("Email").fill(adminEmail);
  await page.getByLabel("Password").fill(adminPassword);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByLabel("6-digit code")).toBeVisible();
  await page.getByLabel("6-digit code").fill("000000");
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByText("That code is not right.")).toBeVisible();
  await page.getByLabel("6-digit code").fill(totpCode(adminSecret));
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("heading", { name: "Parlors" })).toBeVisible({ timeout: 20_000 });
  await page.getByRole("link", { name: "Admins" }).first().click();
  await expect(page.getByRole("heading", { name: "Admins" })).toBeVisible();
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Your name").fill("Direct Owner");
  await page.getByLabel("Parlor name").fill(parlor);
  await page.getByLabel("Station limit").fill("4");
  const until = new Date(Date.now() + 14 * 24 * 3600 * 1000);
  const local = new Date(until.getTime() - until.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
  await page.getByLabel("Valid until").fill(local);
  await page.getByLabel("Initial password").fill(temp);
  await page.locator("form").getByRole("button", { name: "Create admin" }).click();
  await expect(page.getByText("Admin created.")).toBeVisible({ timeout: 20_000 });
  await page.getByRole("button", { name: new RegExp(parlor) }).click();
  await page.getByLabel("Your name").last().fill("Direct Owner Edited");
  await page.getByRole("button", { name: "Save admin" }).click();
  await expect(page.getByText("Admin saved.")).toBeVisible({ timeout: 20_000 });
  await page.getByRole("button", { name: "Disable" }).click();
  await page.getByRole("button", { name: "Disable" }).last().click();
  await expect(page.getByText("Admin disabled.")).toBeVisible({ timeout: 20_000 });
  await page.getByRole("button", { name: "Enable" }).click();
  await expect(page.getByText("Admin enabled.")).toBeVisible({ timeout: 20_000 });
  await page.getByRole("button", { name: adminEmail }).click();
  await page.getByRole("menuitem", { name: "Log out" }).click();
  await expect(page.getByRole("button", { name: "Sign in" })).toBeVisible();
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(temp);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("heading", { name: "Choose a new password" })).toBeVisible({ timeout: 20_000 });
  await page.getByLabel("Current password").fill(temp);
  await page.getByLabel("New password").fill(next);
  await page.getByRole("button", { name: "Change password" }).click();
  await expect(page.getByRole("button", { name: "Sign in" })).toBeVisible({ timeout: 20_000 });
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(next);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("button", { name: "Add station" })).toBeVisible({ timeout: 20_000 });
});

test("owner login without a code still works", async ({ page }) => {
  await page.goto("/login");
  await page.getByLabel("Email").fill("owner@playwright.test");
  await page.getByLabel("Password").fill(ownerPassword);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("button", { name: "Add station" })).toBeVisible({ timeout: 20_000 });
  await expect(page.getByLabel("6-digit code")).toHaveCount(0);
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
