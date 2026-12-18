import { describe, expect, it } from "vitest";
import { PENDING_TIMEOUT_MS, pendingExpired } from "../lib/pending";

describe("pending command timeout", () => {
  it("recovers after 15 seconds", () => {
    expect(PENDING_TIMEOUT_MS).toBe(15_000);
    expect(pendingExpired(1_000, 15_999)).toBe(false);
    expect(pendingExpired(1_000, 16_000)).toBe(true);
  });
});
