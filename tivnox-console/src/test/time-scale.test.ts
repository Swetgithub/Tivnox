import { describe, expect, it } from "vitest";
import { t } from "../lib/strings";

describe("test mode banner", () => {
  it("names the compressed minute in seconds", () => {
    expect(t.testModeBanner.replace("{n}", "1")).toBe("TEST MODE: 1 min = 1 sec");
  });
});
