import { describe, expect, it } from "vitest";
import { digitsOnly, pairingCodeError } from "../lib/pairingCode";

describe("pairing code", () => {
  it("keeps six digits from a pasted value", () => {
    expect(digitsOnly("12 34-56")).toBe("123456");
    expect(digitsOnly("123456789")).toBe("123456");
  });

  it("shows an instant error until the code is six digits", () => {
    expect(pairingCodeError("")).toBeNull();
    expect(pairingCodeError("123")).toBe("Enter the 6-digit code from the TV.");
    expect(pairingCodeError("123456")).toBeNull();
  });
});
