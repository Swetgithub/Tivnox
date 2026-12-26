import { readFileSync } from "node:fs";
import path from "node:path";
import { describe, expect, it } from "vitest";
import { t } from "../lib/strings";

describe("login copy", () => {
  it("uses the login subtitle, not the pairing step", () => {
    expect(t.loginSubtitle).not.toBe(t.pairStep3);
    const source = readFileSync(path.resolve("src/features/auth/LoginPage.tsx"), "utf8");
    expect(source).toContain("t.loginSubtitle");
    expect(source).not.toContain("t.pairStep3");
  });
});
