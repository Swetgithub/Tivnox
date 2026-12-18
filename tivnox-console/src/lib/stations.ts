import { t } from "./strings";
import { formatClock, formatDuration, minutesAgo } from "./time";
import type { StationView, ViewState } from "./types";

export function chipLabel(state: ViewState): string {
  switch (state) {
    case "NO_DEVICE":
      return t.chipNoDevice;
    case "OFFLINE":
      return t.chipOffline;
    case "LOCKED":
      return t.chipLocked;
    case "RELEASED":
      return t.chipReleased;
    case "STARTING":
      return t.chipStarting;
    case "RUNNING":
      return t.chipRunning;
    case "GRACE":
      return t.chipGrace;
    case "EXPIRED":
      return t.chipExpired;
  }
}

export function shortLine(station: StationView, now: number): string {
  if (station.view_state === "OFFLINE") {
    const seen = station.device?.last_seen_at
      ? minutesAgo(station.device.last_seen_at, now) < 1
        ? t.lastSeenJustNow
        : t.lastSeen.replace("{n}", String(minutesAgo(station.device.last_seen_at, now)))
      : t.lastSeenUnknown;
    const session = station.session;
    if (session && (session.state === "STARTING" || session.state === "RUNNING" || session.state === "GRACE")) {
      return `${seen}. ${t.sessionEndsLocally.replace("{time}", formatClock(session.lock_at))}`;
    }
    return seen;
  }
  switch (station.view_state) {
    case "NO_DEVICE":
      return t.lineNoDevice;
    case "LOCKED":
      return t.lineLocked;
    case "RELEASED":
      return t.lineReleased;
    case "STARTING":
      return t.lineStarting;
    case "RUNNING":
      return t.lineRunning;
    case "GRACE":
      return t.lineGrace;
    case "EXPIRED":
      return t.lineExpired;
  }
}

export function summaryLine(stations: StationView[]): string {
  const running = stations.filter((station) => station.view_state === "RUNNING").length;
  const locked = stations.filter((station) => station.view_state === "LOCKED").length;
  const offline = stations.filter((station) => station.view_state === "OFFLINE").length;
  return t.summary
    .replace("{stations}", String(stations.length))
    .replace("{running}", String(running))
    .replace("{locked}", String(locked))
    .replace("{offline}", String(offline));
}

export function nextStationName(names: string[]): string {
  let max = 0;
  for (const name of names) {
    const match = /^PS5-(\d+)$/.exec(name);
    if (match?.[1]) {
      max = Math.max(max, Number(match[1]));
    }
  }
  return `PS5-${String(max + 1).padStart(2, "0")}`;
}

export function paidLabel(seconds: number): string {
  return formatDuration(seconds);
}

export type ActionGate = { ok: true } | { ok: false; reason: string };

export function canStart(station: StationView, live: boolean, pending: boolean): ActionGate {
  if (!live) {
    return { ok: false, reason: t.whyOfflineLink };
  }
  if (pending || station.pending_command) {
    return { ok: false, reason: t.whyPending };
  }
  if (station.view_state === "NO_DEVICE" || station.device == null) {
    return { ok: false, reason: t.whyNoDevice };
  }
  if (station.session) {
    return { ok: false, reason: t.whySessionActive };
  }
  if (station.view_state !== "LOCKED" && station.view_state !== "RELEASED" && station.view_state !== "OFFLINE") {
    return { ok: false, reason: t.whySessionActive };
  }
  return { ok: true };
}

export function canExtend(station: StationView, live: boolean, pending: boolean): ActionGate {
  if (!live) {
    return { ok: false, reason: t.whyOfflineLink };
  }
  if (pending || station.pending_command) {
    return { ok: false, reason: t.whyPending };
  }
  const state = station.view_state === "OFFLINE" ? station.session?.state : station.view_state;
  if (state === "RUNNING" || state === "GRACE") {
    return { ok: true };
  }
  return { ok: false, reason: station.session ? t.whyNotExtend : t.whyNoSession };
}

export function canLock(station: StationView, live: boolean, pending: boolean): ActionGate {
  if (!live) {
    return { ok: false, reason: t.whyOfflineLink };
  }
  if (pending || station.pending_command) {
    return { ok: false, reason: t.whyPending };
  }
  if (station.view_state === "NO_DEVICE" || station.device == null) {
    return { ok: false, reason: t.whyNoDevice };
  }
  return { ok: true };
}

export function canRelease(station: StationView, live: boolean, pending: boolean): ActionGate {
  if (!live) {
    return { ok: false, reason: t.whyOfflineLink };
  }
  if (pending || station.pending_command) {
    return { ok: false, reason: t.whyPending };
  }
  if (station.view_state === "NO_DEVICE" || station.device == null) {
    return { ok: false, reason: t.whyNoDevice };
  }
  if (station.session) {
    return { ok: false, reason: t.whySessionActive };
  }
  if (station.view_state === "RELEASED") {
    return { ok: false, reason: t.whyReleased };
  }
  return { ok: true };
}

export function healthLabel(code: string): string {
  switch (code) {
    case "overlay":
      return t.health_overlay;
    case "boot_receiver":
      return t.health_boot_receiver;
    case "notifications":
      return t.health_notifications;
    case "battery":
      return t.health_battery;
    case "server":
      return t.health_server;
    case "paired":
      return t.health_paired;
    case "permission_missing":
      return t.health_permission_missing;
    default:
      return code;
  }
}
