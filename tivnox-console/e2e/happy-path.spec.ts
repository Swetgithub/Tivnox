import { spawn, type ChildProcess } from "node:child_process";
import path from "node:path";
import { expect, test } from "@playwright/test";

const password = "Playwright-Owner-12";

test("login, add a station, start, extend, lock, release, and start from released", async ({ page }) => {
  const simulator = spawn(process.execPath, ["--experimental-strip-types", "simulator.ts", "--scenario", "hold"], {
    cwd: path.resolve("..", "tivnox-simulator"),
    env: { ...process.env, TIVNOX_BASE_URL: "http://127.0.0.1:8080" },
  });
  try {
    const code = await readCode(simulator);
    await page.goto("/login");
    await page.getByLabel("Email").fill("owner@playwright.test");
    await page.getByLabel("Password").fill(password);
    await page.getByRole("button", { name: "Sign in" }).click();
    await page.getByRole("button", { name: "Add station" }).click();
    const stationName = await page.getByLabel("Station name").inputValue();
    await page.getByLabel("Pairing code").fill(code);
    await page.getByRole("button", { name: "Pair" }).click();
    await expect(page.getByText("Paired. The TV will connect on its own.")).toBeVisible();
    await page.getByRole("button", { name: "Close" }).click();
    const card = page.getByRole("button", { name: `Open ${stationName}` });
    await expect(card).toBeVisible();
    await expect(card.getByText("Released", { exact: true })).toBeVisible({ timeout: 20_000 });
    await card.click();
    const dialog = page.getByRole("dialog").filter({ hasText: stationName });
    await page.getByRole("button", { name: "1 h" }).click();
    await page.getByRole("button", { name: "Start session" }).click();
    await expect(dialog.getByText("Running", { exact: true })).toBeVisible({ timeout: 20_000 });
    await page.getByRole("button", { name: "+15" }).click();
    await page.getByRole("button", { name: "Extend", exact: true }).click();
    await expect(dialog.getByText("The TV applied the command.", { exact: true })).toBeVisible({ timeout: 20_000 });
    await expect(page.getByRole("button", { name: "Lock now" })).toBeEnabled({ timeout: 20_000 });
    await expect(page).not.toHaveURL(/login/);
    await page.getByRole("button", { name: "Lock now" }).click();
    await page.getByRole("button", { name: "Lock this station" }).click();
    await expect(dialog.getByText("Locked", { exact: true })).toBeVisible({ timeout: 20_000 });
    await expect(dialog.getByText("Wait for the current command.")).toHaveCount(0, { timeout: 20_000 });
    await expect(page.getByRole("button", { name: "Release" })).toBeEnabled({ timeout: 20_000 });
    await page.getByRole("button", { name: "Release" }).click();
    await page.getByRole("button", { name: "Release this station" }).click();
    await expect(dialog.getByText("Released", { exact: true })).toBeVisible({ timeout: 20_000 });
    await page.getByRole("button", { name: "1 h" }).click();
    await page.getByRole("button", { name: "Start session" }).click();
    await expect(dialog.getByText("Running", { exact: true })).toBeVisible({ timeout: 20_000 });
    await page.getByRole("button", { name: "Lock now" }).click();
    await page.getByRole("button", { name: "Lock this station" }).click();
    await expect(dialog.getByText("Locked", { exact: true })).toBeVisible({ timeout: 20_000 });
  } finally {
    simulator.kill();
  }
});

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
