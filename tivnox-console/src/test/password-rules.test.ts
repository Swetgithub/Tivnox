import { describe, expect, it } from "vitest";
import { passwordRuleState } from "../lib/passwordRules";

describe("password rules", () => {
  it("requires 12 characters", () => {
    expect(passwordRuleState("short").lengthOk).toBe(false);
    expect(passwordRuleState("twelve-chars").lengthOk).toBe(true);
  });
});
