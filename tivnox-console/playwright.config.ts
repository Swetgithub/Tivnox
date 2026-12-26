process.env.PLAYWRIGHT_BROWSERS_PATH ??= "D:\\playwright-browsers";

import { defineConfig, devices } from "@playwright/test";

const password = "Playwright-Owner-12";

export default defineConfig({
  testDir: "./e2e",
  timeout: 120_000,
  workers: 1,
  use: {
    baseURL: "http://localhost:5173",
    ...devices["Desktop Chrome"],
  },
  webServer: [
    {
      command:
        "gradlew.bat bootRun --args=\"--tivnox.operator.action=create-tenant --tenant-name=PlaywrightParlor --owner-email=owner@playwright.test --owner-password=" +
        password +
        "\"",
      cwd: "../tivnox-server",
      url: "http://127.0.0.1:8080/actuator/health",
      timeout: 180_000,
      reuseExistingServer: true,
      env: {
        ...process.env,
        GRADLE_USER_HOME: "D:\\gradle",
        SPRING_PROFILES_ACTIVE: "dev",
        TIVNOX_POSTGRES_EMBEDDED: "true",
        TIVNOX_TIME_SCALE: "60",
      },
    },
    {
      command: "npm run dev -- --host localhost --port 5173",
      url: "http://localhost:5173",
      reuseExistingServer: true,
      timeout: 120_000,
    },
  ],
});
