import { createHmac } from "node:crypto";
import { spawn, type ChildProcess } from "node:child_process";
import path from "node:path";
import { expect, test } from "@playwright/test";

const adminEmail = "admin@tivnox.local";
const adminPassword = "Platform-Admin-12";
const adminSecret = "JBSWY3DPEHPK3PXP";
const ownerPassword = "Invited-Owner-12";

test("invite, set password, login, pair, and start a session", async ({ page }) => {
  const ownerEmail = `invited-${Date.now()}@playwright.test`;
  await page.goto("/login");
  await page.getByLabel("Email").fill(adminEmail);
  await page.getByLabel("Password").fill(adminPassword);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByLabel("6-digit code")).toBeVisible();
  await page.getByLabel("6-digit code").fill(totpCode(adminSecret));
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("heading", { name: "Parlors" })).toBeVisible({ timeout: 20_000 });
  await page.getByLabel("Email").fill(ownerEmail);
  await page.getByLabel("Parlor name").fill("Invite Parlor");
  await page.getByLabel("Station limit").fill("4");
  const until = new Date(Date.now() + 14 * 24 * 3600 * 1000);
  const local = new Date(until.getTime() - until.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
  await page.getByLabel("Valid until").fill(local);
  await page.getByRole("button", { name: "Invite owner" }).click();
  const link = page.getByRole("link").filter({ hasText: "/invite?token=" });
  await expect(link).toBeVisible({ timeout: 20_000 });
  const href = await link.getAttribute("href");
  await page.goto(href ?? "/login");
  await page.getByLabel("New password").fill(ownerPassword);
  await page.getByRole("button", { name: "Set password" }).click();
  await expect(page.getByText("Password saved. Sign in.")).toBeVisible();
  await page.getByRole("link", { name: "Sign in" }).click();
  await page.getByLabel("Email").fill(ownerEmail);
  await page.getByLabel("Password").fill(ownerPassword);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("button", { name: "Add station" })).toBeVisible({ timeout: 20_000 });

  const simulator = spawn(process.execPath, ["--experimental-strip-types", "simulator.ts", "--scenario", "hold"], {
    cwd: path.resolve("..", "tivnox-simulator"),
    env: { ...process.env, TIVNOX_BASE_URL: "http://127.0.0.1:8080" },
  });
  try {
    const code = await readCode(simulator);
    await page.getByRole("button", { name: "Add station" }).click();
    const stationName = await page.getByLabel("Station name").inputValue();
    await page.getByLabel("Pairing code").fill(code);
    await page.getByRole("button", { name: "Pair" }).click();
    await expect(page.getByText("Paired. The TV will connect on its own.")).toBeVisible();
    await page.getByRole("button", { name: "Close" }).click();
    const card = page.getByRole("button", { name: `Open ${stationName}` });
    await expect(card).toBeVisible();
    await card.click();
    await page.getByRole("button", { name: "1 h" }).click();
    await page.getByRole("button", { name: "Start session" }).click();
    await expect(page.getByRole("dialog").filter({ hasText: stationName }).getByText("Running", { exact: true })).toBeVisible({
      timeout: 20_000,
    });
  } finally {
    simulator.kill();
  }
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

function readCode(child: ChildProcess): Promise<string> {
  return new Promise((resolve, reject) => {
    let buffer = "";
    const timer = setTimeout(() => reject(new Error("pairing code was not printed: " + buffer)), 20_000);
    child.stdout?.on("data", (chunk: Buffer) => {
      buffer += chunk.toString();
      const match = /CODE (\d{6})/.exec(buffer);
      if (match?.[1]) {
        clearTimeout(timer);
        resolve(match[1]);
      }
    });
    child.stderr?.on("data", (chunk: Buffer) => {
      buffer += chunk.toString();
    });
    child.on("exit", (status) => {
      clearTimeout(timer);
      reject(new Error("simulator exited " + status + " " + buffer));
    });
  });
}
