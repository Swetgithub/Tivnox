import { afterEach, describe, expect, it, vi } from "vitest";
import { refresh } from "../lib/api";
import { getAccessToken, setAccessToken } from "../lib/token";

afterEach(() => {
  vi.unstubAllGlobals();
  setAccessToken(null);
});

describe("access token", () => {
  it("refresh stores the token in memory and sends the csrf header", async () => {
    const setItem = vi.spyOn(Storage.prototype, "setItem");
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        new Response(JSON.stringify({ access_token: "memory-token", token_type: "Bearer", expires_in: 900 }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        }),
      ),
    );
    await refresh();
    const init = vi.mocked(fetch).mock.calls[0]?.[1];
    expect(new Headers(init?.headers).get("X-Tivnox-Request")).toBe("1");
    expect((init as RequestInit).credentials).toBe("include");
    expect(getAccessToken()).toBe("memory-token");
    expect(setItem).not.toHaveBeenCalled();
  });
});
