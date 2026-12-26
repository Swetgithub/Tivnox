/** Shapes taken from contracts/openapi/tivnox-v1.yaml and the JSON the server already emits. */

export const VIEW_STATES = [
  "NO_DEVICE",
  "OFFLINE",
  "LOCKED",
  "RELEASED",
  "STARTING",
  "RUNNING",
  "GRACE",
  "EXPIRED",
] as const;

export type ViewState = (typeof VIEW_STATES)[number];

export type ControlLevel = "FULL" | "BASIC";

export type DeviceView = {
  online: boolean;
  last_seen_at: string | null;
  app_version: string | null;
};

export type SessionView = {
  id: string;
  state: string;
  started_by: string | null;
  start_at: string;
  paid_end_at: string;
  lock_at: string;
  paid_seconds: number;
  grace_seconds: number;
  extended_seconds: number;
};

export type PendingCommand = {
  id: string;
  type: string;
  status: string;
};

export type StationView = {
  id: string;
  name: string;
  control_mode: "AGENT" | "GATEWAY";
  control_level: ControlLevel;
  view_state: ViewState;
  device: DeviceView | null;
  device_health?: { failed: string[] } | null;
  session: SessionView | null;
  pending_command: PendingCommand | null;
  server_time: string;
};

export type Page<T> = {
  items: T[];
  next_cursor?: string;
};

export type Problem = {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  code?: string;
  errors?: Record<string, string>;
  retry_after?: number;
};

export type TokenResponse = {
  access_token: string;
  token_type: string;
  expires_in: number;
};

export type Me = {
  id: string;
  email: string;
  role: "OWNER" | "STAFF" | "PLATFORM_ADMIN";
  tenantName: string;
  serverTime: string;
  timeScale: number;
  secondsPerOwnerMinute: number;
  displayName?: string | null;
  phone?: string | null;
  totpEnabled?: boolean;
  tenantStatus?: string;
  maxStations?: number;
  validUntil?: string | null;
  stationsUsed?: number;
  mustChangePassword?: boolean;
  requireTwoFactor?: boolean;
};

export type PlatformAdmin = {
  tenant_id: string;
  user_id: string;
  email: string;
  display_name: string | null;
  phone: string | null;
  parlor_name: string;
  user_status: string;
  tenant_status: string;
  max_stations: number;
  valid_until: string | null;
  stations_used: number;
  last_login_at: string | null;
  must_change_password: boolean;
};

export type PlatformTenant = {
  id: string;
  name: string;
  status: string;
  max_stations: number;
  valid_until: string | null;
  owner_email: string | null;
  stations_used: number;
  last_login_at: string | null;
};

export type PlatformStation = {
  id: string;
  name: string;
  archived: boolean;
};

export type PaymentRow = {
  id: string;
  amount_paise: number;
  paid_on: string;
  mode: string;
  reference: string;
  period_start: string;
  period_end: string;
};

export type StaffMember = {
  id: string;
  email: string;
  role: string;
  status: string;
};

export type Settings = {
  final_warning_enabled: boolean;
  default_grace_minutes: number;
};

export type AuditRow = {
  id: string;
  actor_type: string;
  actor_id: string;
  action: string;
  target_type: string;
  target_id: string | null;
  created_at: string | number;
};

export type HistoryItem = {
  id: string;
  state: string;
  started_by: string | null;
  start_at: string;
  paid_end_at: string;
  lock_at: string;
  ended_at: string | null;
  end_reason: string | null;
  paid_seconds: number;
  grace_seconds: number;
  extended_seconds: number;
};

export type AcceptedCommand = {
  command_id: string;
  station: StationView;
};

export type CommandResult = {
  v: number;
  type: "command.result";
  command_id: string;
  result: "APPLIED" | "REJECTED" | "EXPIRED" | string;
  reason?: string;
};

export type StationUpdated = {
  v: number;
  type: "station.updated";
  station: StationView;
};

export type StationRemoved = {
  v: number;
  type: "station.removed";
  station_id?: string;
};

export type ServerHello = {
  v: number;
  type: "server.hello";
  payload?: { server_time?: string };
};

export type ConsoleEvent = StationUpdated | StationRemoved | CommandResult | ServerHello;
