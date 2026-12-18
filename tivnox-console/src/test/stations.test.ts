import { describe, expect, it } from "vitest";
import { chipLabel, nextStationName, shortLine, summaryLine } from "../lib/stations";
import { VIEW_STATES, type StationView } from "../lib/types";

function station(patch: Partial<StationView>): StationView {
  return {
    id: "6f1c9c2e-1b7a-4e2a-9c3d-777777777777",
    name: "PS5-01",
    control_mode: "AGENT",
    control_level: "FULL",
    view_state: "LOCKED",
    device: { online: true, last_seen_at: "2026-12-12T12:00:00Z", app_version: "1.0.0" },
    session: null,
    pending_command: null,
    server_time: "2026-12-12T12:00:00Z",
    ...patch,
  };
}

describe("station states", () => {
  it("names every view state from the contract", () => {
    expect(VIEW_STATES.map((state) => chipLabel(state))).toEqual([
      "No device connected",
      "Offline",
      "Locked",
      "Released",
      "Starting",
      "Running",
      "Extra time",
      "Time over",
    ]);
  });

  it("uses the spec short lines", () => {
    const now = Date.parse("2026-12-12T12:05:00Z");
    expect(shortLine(station({ view_state: "NO_DEVICE", device: null }), now)).toBe("Add a TV to this station");
    expect(shortLine(station({ view_state: "LOCKED" }), now)).toBe("Ready");
    expect(shortLine(station({ view_state: "RELEASED" }), now)).toBe("Normal TV");
    expect(shortLine(station({ view_state: "STARTING" }), now)).toBe("Countdown");
    expect(shortLine(station({ view_state: "RUNNING" }), now)).toBe("In session");
    expect(shortLine(station({ view_state: "GRACE" }), now)).toBe("Paid time over");
    expect(shortLine(station({ view_state: "EXPIRED" }), now)).toBe("Locking");
    expect(shortLine(station({ view_state: "OFFLINE", device: { online: false, last_seen_at: "2026-12-12T12:00:00Z", app_version: "1.0.0" } }), now)).toBe(
      "Last seen 5 min ago",
    );
  });

  it("suggests the next PS5 name and the summary line", () => {
    expect(nextStationName(["PS5-01", "Front"])).toBe("PS5-02");
    const line = summaryLine([
      station({ view_state: "RUNNING" }),
      station({ id: "b", view_state: "LOCKED" }),
      station({ id: "c", view_state: "OFFLINE" }),
    ]);
    expect(line).toBe("3 stations · 1 running · 1 locked · 1 offline");
  });
});
