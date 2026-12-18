import { describe, expect, it } from "vitest";
import { sessionTiming } from "../lib/sessionTiming";

const session = {
  start_at: "2026-12-18T12:00:03Z",
  paid_end_at: "2026-12-18T13:00:03Z",
  lock_at: "2026-12-18T13:10:03Z",
};

describe("session timing from server timestamps", () => {
  it.each([
    {
      name: "paid running",
      now: "2026-12-18T12:30:03Z",
      paidRemainingMs: 30 * 60 * 1000,
      extraRemainingMs: 10 * 60 * 1000,
      extraMs: 10 * 60 * 1000,
    },
    {
      name: "grace",
      now: "2026-12-18T13:04:03Z",
      paidRemainingMs: 0,
      extraRemainingMs: 6 * 60 * 1000,
      extraMs: 10 * 60 * 1000,
    },
    {
      name: "after extend during running, extra window stays the grace length",
      now: "2026-12-18T12:30:03Z",
      session: {
        start_at: "2026-12-18T12:00:03Z",
        paid_end_at: "2026-12-18T13:15:03Z",
        lock_at: "2026-12-18T13:25:03Z",
      },
      paidRemainingMs: 45 * 60 * 1000,
      extraRemainingMs: 10 * 60 * 1000,
      extraMs: 10 * 60 * 1000,
    },
  ])("$name", ({ now, paidRemainingMs, extraRemainingMs, extraMs, session: override }) => {
    const timing = sessionTiming(override ?? session, Date.parse(now));
    expect(timing.paidRemainingMs).toBe(paidRemainingMs);
    expect(timing.extraRemainingMs).toBe(extraRemainingMs);
    expect(timing.extraMs).toBe(extraMs);
    expect(timing.paidMs).toBe(Date.parse((override ?? session).paid_end_at) - Date.parse((override ?? session).start_at));
  });
});
