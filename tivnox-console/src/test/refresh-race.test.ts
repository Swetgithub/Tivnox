import { afterEach, describe, expect, it, vi } from "vitest";
import { api } from "../lib/api";
import { setAccessToken } from "../lib/token";

afterEach(() => {
  vi.unstubAllGlobals();
  setAccessToken(null);
});

describe("401 refresh", () => {
  it("refreshes once when two requests expire together", async () => {
    setAccessToken("expired");
    let refreshCalls = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo, init?: RequestInit) => {
        const url = String(input);
        if (url.endsWith("/api/v1/auth/refresh")) {
          refreshCalls += 1;
          await new Promise((resolve) => setTimeout(resolve, 30));
          return new Response(JSON.stringify({ access_token: "fresh", token_type: "Bearer", expires_in: 900 }), {
            status: 200,
            headers: { "Content-Type": "application/json" },
          });
        }
        const headers = new Headers(init?.headers);
        if (headers.get("Authorization") === "Bearer fresh") {
          if (url.includes("/stations")) {
            return new Response(JSON.stringify({ items: [] }), { status: 200, headers: { "Content-Type": "application/json" } });
          }
          return new Response(
            JSON.stringify({ id: "1", email: "a@b.c", role: "OWNER", tenantName: "P", serverTime: "2026-12-18T12:00:00Z", timeScale: 1, secondsPerOwnerMinute: 60 }),
            { status: 200, headers: { "Content-Type": "application/json" } },
          );
        }
        return new Response(JSON.stringify({ code: "AUTH_FAILED", detail: "Authentication is required." }), {
          status: 401,
          headers: { "Content-Type": "application/json" },
        });
      }),
    );
    await Promise.all([api.stations(), api.me()]);
    expect(refreshCalls).toBe(1);
  });
});
