import { t } from "./strings";
import { getAccessToken, setAccessToken } from "./token";
import type {
  AcceptedCommand,
  AuditRow,
  HistoryItem,
  Me,
  Page,
  PaymentRow,
  PlatformAdmin,
  PlatformStation,
  PlatformTenant,
  Problem,
  Settings,
  StaffMember,
  StationView,
  TokenResponse,
} from "./types";

function apiBase(): string {
  if (typeof window !== "undefined") {
    const runtime = (window as Window & { __TIVNOX_API_BASE__?: string }).__TIVNOX_API_BASE__;
    if (runtime) {
      return runtime;
    }
  }
  return import.meta.env.VITE_API_BASE ?? "";
}

const base = apiBase();

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: Record<string, string>;
  readonly retryAfter: number | null;

  constructor(status: number, code: string, detail: string, fieldErrors: Record<string, string> = {}, retryAfter: number | null = null) {
    super(detail);
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
    this.retryAfter = retryAfter;
  }
}

type Options = {
  method?: string;
  body?: unknown;
  idempotencyKey?: string;
  auth?: boolean;
};

let refreshTimer = 0;
let refreshInFlight: Promise<TokenResponse> | null = null;

export function armRefresh(expiresInSeconds: number): void {
  if (typeof window === "undefined") {
    return;
  }
  window.clearTimeout(refreshTimer);
  const delay = Math.max(30, expiresInSeconds - 60) * 1000;
  refreshTimer = window.setTimeout(() => {
    void refresh().catch(() => setAccessToken(null));
  }, delay);
}

export async function refresh(): Promise<TokenResponse> {
  if (refreshInFlight) {
    return refreshInFlight;
  }
  refreshInFlight = doRefresh().finally(() => {
    refreshInFlight = null;
  });
  return refreshInFlight;
}

async function doRefresh(): Promise<TokenResponse> {
  const response = await fetch(`${base}/api/v1/auth/refresh`, {
    method: "POST",
    credentials: "include",
    headers: { "X-Tivnox-Request": "1" },
  });
  if (!response.ok) {
    setAccessToken(null);
    if (typeof window !== "undefined" && !window.location.pathname.startsWith("/login")) {
      window.location.assign("/login");
    }
    throw await problem(response);
  }
  const body = (await response.json()) as TokenResponse;
  setAccessToken(body.access_token);
  armRefresh(body.expires_in);
  return body;
}

async function send(path: string, options: Options, retry: boolean): Promise<Response> {
  const headers = new Headers();
  headers.set("X-Tivnox-Request", "1");
  if (options.body !== undefined) {
    headers.set("Content-Type", "application/json");
  }
  if (options.idempotencyKey) {
    headers.set("Idempotency-Key", options.idempotencyKey);
  }
  if (options.auth !== false) {
    const token = getAccessToken();
    if (token) {
      headers.set("Authorization", `Bearer ${token}`);
    }
  }
  const response = await fetch(`${base}${path}`, {
    method: options.method ?? "GET",
    credentials: "include",
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  });
  if (response.status === 401 && retry && options.auth !== false && !path.endsWith("/auth/login")) {
    await refresh();
    return send(path, options, false);
  }
  return response;
}

async function problem(response: Response): Promise<ApiError> {
  let body: Problem = {};
  try {
    body = (await response.json()) as Problem;
  } catch {
    body = {};
  }
  const retryHeader = response.headers.get("Retry-After");
  const retryAfter = body.retry_after ?? (retryHeader && /^\d+$/.test(retryHeader) ? Number(retryHeader) : null);
  return new ApiError(response.status, body.code ?? "UNKNOWN", body.detail ?? "", body.errors ?? {}, retryAfter);
}

async function ok<T>(response: Response): Promise<T> {
  if (!response.ok) {
    throw await problem(response);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export const api = {
  login(email: string, password: string, totp?: string) {
    return send("/api/v1/auth/login", { method: "POST", auth: false, body: { email, password, ...(totp ? { totp } : {}) } }, false).then((response) =>
      ok<TokenResponse>(response).then((body) => {
        setAccessToken(body.access_token);
        armRefresh(body.expires_in);
        return body;
      }),
    );
  },
  logout() {
    return send("/api/v1/auth/logout", { method: "POST" }, false).finally(() => setAccessToken(null));
  },
  me() {
    return send("/api/v1/auth/me", {}, true).then((response) => ok<Me>(response));
  },
  password(currentPassword: string, newPassword: string) {
    return send("/api/v1/auth/password", { method: "POST", body: { currentPassword, newPassword } }, true).then((response) =>
      ok<void>(response),
    );
  },
  setupTotp() {
    return send("/api/v1/auth/2fa/setup", { method: "POST" }, true).then((response) => ok<{ secret: string; otpauth_uri: string }>(response));
  },
  enableTotp(code: string) {
    return send("/api/v1/auth/2fa/enable", { method: "POST", body: { code } }, true).then((response) =>
      ok<{ recovery_codes: string[] }>(response),
    );
  },
  disableTotp(password: string, code: string) {
    return send("/api/v1/auth/2fa/disable", { method: "POST", body: { password, code } }, true).then((response) => ok<void>(response));
  },
  stations(cursor?: string) {
    const query = cursor ? `?cursor=${encodeURIComponent(cursor)}` : "";
    return send(`/api/v1/stations${query}`, {}, true).then((response) => ok<Page<StationView>>(response));
  },
  station(id: string) {
    return send(`/api/v1/stations/${id}`, {}, true).then((response) => ok<StationView>(response));
  },
  rename(id: string, name: string) {
    return send(`/api/v1/stations/${id}`, { method: "PATCH", body: { name } }, true).then((response) => ok<StationView>(response));
  },
  archive(id: string) {
    return send(`/api/v1/stations/${id}`, { method: "DELETE" }, true).then((response) => ok<void>(response));
  },
  unlink(id: string) {
    return send(`/api/v1/stations/${id}/unlink`, { method: "POST" }, true).then((response) => ok<void>(response));
  },
  pair(body: { code: string; name?: string; station_id?: string }) {
    return send("/api/v1/stations/pair", { method: "POST", body }, true).then((response) =>
      ok<{ station_id: string; device_id: string }>(response),
    );
  },
  start(id: string, paidMinutes: number, graceMinutes: number, idempotencyKey: string) {
    return send(
      `/api/v1/stations/${id}/sessions`,
      { method: "POST", idempotencyKey, body: { paid_minutes: paidMinutes, grace_minutes: graceMinutes } },
      true,
    ).then((response) => ok<AcceptedCommand>(response));
  },
  extend(id: string, addMinutes: number, idempotencyKey: string) {
    return send(
      `/api/v1/stations/${id}/sessions/current/extend`,
      { method: "POST", idempotencyKey, body: { add_minutes: addMinutes } },
      true,
    ).then((response) => ok<AcceptedCommand>(response));
  },
  lock(id: string, idempotencyKey: string) {
    return send(`/api/v1/stations/${id}/lock`, { method: "POST", idempotencyKey }, true).then((response) =>
      ok<AcceptedCommand>(response),
    );
  },
  release(id: string, idempotencyKey: string) {
    return send(`/api/v1/stations/${id}/release`, { method: "POST", idempotencyKey }, true).then((response) =>
      ok<AcceptedCommand>(response),
    );
  },
  history(id: string) {
    return send(`/api/v1/stations/${id}/sessions`, {}, true).then((response) => ok<Page<HistoryItem>>(response));
  },
  staff(cursor?: string) {
    const query = cursor ? `?cursor=${encodeURIComponent(cursor)}` : "";
    return send(`/api/v1/staff${query}`, {}, true).then((response) => ok<Page<StaffMember>>(response));
  },
  createStaff(email: string, password: string) {
    return send("/api/v1/staff", { method: "POST", body: { email, password } }, true).then((response) => ok<StaffMember>(response));
  },
  patchStaff(id: string, body: { status?: string; password?: string }) {
    return send(`/api/v1/staff/${id}`, { method: "PATCH", body }, true).then((response) => ok<{ id: string }>(response));
  },
  audit() {
    return send("/api/v1/audit", {}, true).then((response) => ok<Page<AuditRow>>(response));
  },
  settings() {
    return send("/api/v1/settings", {}, true).then((response) => ok<Settings>(response));
  },
  patchSettings(body: Partial<Settings>) {
    return send("/api/v1/settings", { method: "PATCH", body }, true).then((response) => ok<Settings>(response));
  },
  ticket() {
    return send("/api/v1/realtime/tickets", { method: "POST" }, true).then((response) =>
      ok<{ ticket: string; expires_in: number }>(response),
    );
  },
  forgot(email: string) {
    return send("/api/v1/auth/forgot", { method: "POST", auth: false, body: { email } }, false).then((response) =>
      ok<{ detail: string }>(response),
    );
  },
  reset(token: string, password: string) {
    return send("/api/v1/auth/reset", { method: "POST", auth: false, body: { token, password } }, false).then((response) =>
      ok<void>(response),
    );
  },
  acceptInvite(token: string, password: string) {
    return send("/api/v1/auth/invite", { method: "POST", auth: false, body: { token, password } }, false).then((response) =>
      ok<void>(response),
    );
  },
  profile(body: { displayName?: string; phone?: string; parlorName?: string }) {
    return send("/api/v1/auth/profile", { method: "PATCH", body }, true).then((response) => ok<void>(response));
  },
  platformTenants() {
    return send("/api/v1/platform/tenants", {}, true).then((response) => ok<PlatformTenant[]>(response));
  },
  inviteOwner(body: { email: string; parlorName: string; maxStations: number; validUntil: string }) {
    return send("/api/v1/platform/tenants", { method: "POST", body }, true).then((response) =>
      ok<{ tenant_id: string; owner_email: string; invite_url: string }>(response),
    );
  },
  resendInvite(id: string) {
    return send(`/api/v1/platform/tenants/${id}/resend`, { method: "POST" }, true).then((response) =>
      ok<{ invite_url: string }>(response),
    );
  },
  suspendTenant(id: string) {
    return send(`/api/v1/platform/tenants/${id}/suspend`, { method: "POST" }, true).then((response) =>
      ok<{ status: string }>(response),
    );
  },
  reactivateTenant(id: string) {
    return send(`/api/v1/platform/tenants/${id}/reactivate`, { method: "POST" }, true).then((response) =>
      ok<{ status: string }>(response),
    );
  },
  editPlan(id: string, body: { maxStations?: number; validUntil?: string }) {
    return send(`/api/v1/platform/tenants/${id}`, { method: "PATCH", body }, true).then((response) => ok<{ id: string }>(response));
  },
  platformStations(id: string) {
    return send(`/api/v1/platform/tenants/${id}/stations`, {}, true).then((response) => ok<PlatformStation[]>(response));
  },
  platformPayments(id: string) {
    return send(`/api/v1/platform/tenants/${id}/payments`, {}, true).then((response) => ok<PaymentRow[]>(response));
  },
  platformAdmins(query?: string) {
    const suffix = query && query.trim() ? `?q=${encodeURIComponent(query.trim())}` : "";
    return send(`/api/v1/platform/admins${suffix}`, {}, true).then((response) => ok<PlatformAdmin[]>(response));
  },
  createAdmin(body: {
    email: string;
    displayName?: string;
    parlorName: string;
    phone?: string;
    maxStations: number;
    validUntil: string;
    password: string;
    mustChangePassword: boolean;
  }) {
    return send("/api/v1/platform/admins", { method: "POST", body }, true).then((response) =>
      ok<{ tenant_id: string; user_id: string; owner_email: string }>(response),
    );
  },
  editAdmin(
    id: string,
    body: { email?: string; displayName?: string; phone?: string; parlorName?: string; maxStations?: number; validUntil?: string },
  ) {
    return send(`/api/v1/platform/admins/${id}`, { method: "PATCH", body }, true).then((response) => ok<{ id: string }>(response));
  },
  resetAdminPassword(id: string, password: string, mustChangePassword: boolean) {
    return send(`/api/v1/platform/admins/${id}/reset-password`, { method: "POST", body: { password, mustChangePassword } }, true).then(
      (response) => ok<{ id: string }>(response),
    );
  },
  disableAdmin(id: string) {
    return send(`/api/v1/platform/admins/${id}/disable`, { method: "POST" }, true).then((response) => ok<{ status: string }>(response));
  },
  enableAdmin(id: string) {
    return send(`/api/v1/platform/admins/${id}/enable`, { method: "POST" }, true).then((response) => ok<{ status: string }>(response));
  },
  resendAdminInvite(id: string) {
    return send(`/api/v1/platform/admins/${id}/resend`, { method: "POST" }, true).then((response) =>
      ok<{ invite_url: string }>(response),
    );
  },
  archiveAdmin(id: string) {
    return send(`/api/v1/platform/admins/${id}/archive`, { method: "POST" }, true).then((response) => ok<{ status: string }>(response));
  },
  addPayment(
    id: string,
    body: { amountPaise: number; paidOn: string; mode: string; reference: string; periodStart: string; periodEnd: string },
  ) {
    return send(`/api/v1/platform/tenants/${id}/payments`, { method: "POST", body }, true).then((response) =>
      ok<{ id: string }>(response),
    );
  },
};

export function messageFor(error: unknown, fallback: string): string {
  if (error instanceof ApiError) {
    if (error.status === 401) {
      return fallback;
    }
    if (error.status === 429 || error.code === "RATE_LIMITED") {
      return t.rateLimited;
    }
  }
  return fallback;
}
