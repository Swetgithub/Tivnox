import { spawnSync } from "node:child_process";
import { readFileSync, writeFileSync, unlinkSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import WebSocket from "ws";

type Envelope = {
  v: number;
  type: string;
  id: string;
  ts: string;
  payload: Record<string, unknown> | null;
};

type Deadlines = { start_at: string; paid_end_at: string; lock_at: string };

const scenario = argument("--scenario");
const base = process.env.TIVNOX_BASE_URL ?? "http://127.0.0.1:8080";
const schema = JSON.parse(readFileSync(new URL("../contracts/device-protocol/v1/envelope.schema.json", import.meta.url), "utf8")) as {
  required: string[];
  additionalProperties: boolean;
  properties: { v: { const: number } };
};

class Engine {
  state = "RELEASED";
  deadlines: Deadlines | null = null;
  sessionId: string | null = null;
  anchorServer = 0;
  anchorElapsed = 0;
  anchored = false;
  lastServerTime = 0;
  jumped = false;
  seen: string[] = ["RELEASED"];

  now(): number {
    if (this.jumped) {
      return this.lastServerTime - 120_000;
    }
    if (this.anchored) {
      return this.anchorServer + (performance.now() - this.anchorElapsed);
    }
    return Date.now();
  }

  note(state: string) {
    if (this.seen[this.seen.length - 1] !== state) {
      this.seen.push(state);
    }
  }

  tick() {
    if (this.jumped && this.lastServerTime > 0 && this.now() < this.lastServerTime) {
      this.state = "LOCKED";
      this.deadlines = null;
      this.note(this.state);
      return;
    }
    if (!this.deadlines) {
      if (this.state !== "RELEASED") {
        this.state = "LOCKED";
      }
      this.note(this.state);
      return;
    }
    const now = this.now();
    const start = Date.parse(this.deadlines.start_at);
    const paid = Date.parse(this.deadlines.paid_end_at);
    const lock = Date.parse(this.deadlines.lock_at);
    let next = this.state;
    if (next === "STARTING" && now >= start) next = "RUNNING";
    if (next === "RUNNING" && now >= paid) next = "GRACE";
    if (next === "GRACE" && now >= lock) next = "EXPIRED";
    if (next === "EXPIRED" && now >= lock + 10_000) next = "LOCKED";
    this.state = next;
    if (next === "LOCKED") {
      this.deadlines = null;
    }
    this.note(this.state);
  }

  apply(payload: Record<string, unknown>) {
    const cmd = String(payload.cmd ?? "");
    if (cmd === "SESSION_START" || cmd === "SESSION_EXTEND") {
      this.sessionId = String(payload.session_id);
      this.deadlines = {
        start_at: String(cmd === "SESSION_START" ? payload.start_at : this.deadlines?.start_at),
        paid_end_at: String(payload.paid_end_at),
        lock_at: String(payload.lock_at)
      };
      if (cmd === "SESSION_START") {
        this.state = "STARTING";
      }
    } else if (cmd === "LOCK_NOW" || cmd === "UNPAIR") {
      this.state = "LOCKED";
      this.deadlines = null;
      this.sessionId = null;
    } else if (cmd === "RELEASE") {
      this.state = "RELEASED";
      this.deadlines = null;
      this.sessionId = null;
    } else if (cmd === "SYNC") {
      const session = payload.session as { id?: string; start_at?: string; paid_end_at?: string; lock_at?: string } | null;
      if (!session) {
        this.state = String(payload.state ?? "LOCKED") === "RELEASED" ? "RELEASED" : "LOCKED";
        this.deadlines = null;
        this.sessionId = null;
      } else {
        this.sessionId = String(session.id);
        this.deadlines = {
          start_at: String(session.start_at),
          paid_end_at: String(session.paid_end_at),
          lock_at: String(session.lock_at)
        };
        this.state = String(payload.state ?? "LOCKED");
      }
    }
    this.note(this.state);
    this.tick();
  }
}

type Live = {
  send(message: Envelope): void;
  next(ms: number): Promise<string>;
  close(): void;
};

if (process.env.TIVNOX_RESUME) {
  await resume(process.env.TIVNOX_RESUME);
} else {
  await run();
}

async function run() {
  if (scenario === "hold") {
    await hold();
    return;
  }
  if (scenario === "released-boot") {
    await releasedBoot();
    return;
  }
  if (scenario === "offline-local-release") {
    await offlineLocalRelease();
    return;
  }
  if (scenario === "load") {
    await load();
    return;
  }
  const email = required("TIVNOX_EMAIL");
  const password = required("TIVNOX_PASSWORD");
  const access = await login(email, password);
  const paired = await pair(access, "SIM-" + scenario);
  const engine = new Engine();
  if (scenario === "revoked-token") {
    const socket = await connect(paired.token);
    await hello(socket, paired.deviceId, engine);
    socket.close();
    const unlinked = await fetch(`${base}/api/v1/stations/${paired.stationId}/unlink`, {
      method: "POST",
      headers: { authorization: `Bearer ${access}` }
    });
    if (!unlinked.ok) {
      fail("unlink failed " + unlinked.status);
    }
    try {
      await connect(paired.token);
      fail("revoked token was accepted");
    } catch (error) {
      const status = (error as { statusCode?: number }).statusCode;
      if (status !== 401) {
        fail("expected 401, got " + status);
      }
    }
    finish({ revoked: true });
    return;
  }

  const socket = await connect(paired.token);
  await hello(socket, paired.deviceId, engine);
  if (scenario === "clock-jump") {
    await start(access, paired.stationId);
    const command = await waitCommand(socket, "SESSION_START");
    engine.apply(command.payload);
    ack(socket, command.id, "APPLIED");
    engine.anchored = false;
    engine.jumped = true;
    engine.tick();
    if (engine.state !== "LOCKED") {
      fail("clock jump left the device in " + engine.state);
    }
    finish({ states: engine.seen });
    return;
  }

  await start(access, paired.stationId);
  const command = await waitCommand(socket, "SESSION_START");
  const paidGap = Date.parse(String(command.payload.paid_end_at)) - Date.parse(String(command.payload.start_at));
  const lockGap = Date.parse(String(command.payload.lock_at)) - Date.parse(String(command.payload.paid_end_at));
  if (paidGap !== 1000 || lockGap !== 1000) {
    fail("deadlines were not absolute one-minute compressed gaps: " + paidGap + "," + lockGap);
  }
  if (scenario === "slow-ack") {
    await sleep(4000);
  }
  if (scenario === "reject-command") {
    ack(socket, command.id, "REJECTED", "overlay_failed");
    finish({ rejected: true });
    return;
  }
  if (scenario === "never-ack") {
    const started = Date.now();
    while (Date.now() - started < 20_000) {
      const view = await station(access, paired.stationId);
      if (view.pending_command == null) {
        finish({ expired: true });
        return;
      }
      await sleep(300);
    }
    fail("start command did not expire");
  }
  engine.apply(command.payload);
  ack(socket, command.id, "APPLIED");
  if (scenario === "reboot") {
    await until(engine, "RUNNING", 10_000);
    const file = join(tmpdir(), "tivnox-reboot-" + crypto.randomUUID() + ".json");
    writeFileSync(file, JSON.stringify({
      token: paired.token,
      deviceId: paired.deviceId,
      state: engine.state,
      deadlines: engine.deadlines,
      sessionId: engine.sessionId,
      lastServerTime: engine.lastServerTime
    }));
    socket.close();
    const child = spawnSync(process.execPath, ["--experimental-strip-types", fileURLToPath(import.meta.url), "--scenario", "reboot"], {
      env: { ...process.env, TIVNOX_RESUME: file },
      encoding: "utf8"
    });
    if (child.stdout) {
      process.stdout.write(child.stdout);
    }
    try {
      unlinkSync(file);
    } catch {
      // The temp file is only the reboot snapshot.
    }
    process.exit(child.status ?? 1);
  }
  if (scenario === "drop-connection") {
    await until(engine, "RUNNING", 10_000);
    socket.close();
  }
  await until(engine, "LOCKED", scenario === "drop-connection" ? 20_000 : 25_000);
  finish({ states: engine.seen, dropped: scenario === "drop-connection" });
}

async function resume(file: string) {
  const saved = JSON.parse(readFileSync(file, "utf8")) as {
    token: string;
    deviceId: string;
    state: string;
    deadlines: Deadlines | null;
    sessionId: string | null;
    lastServerTime: number;
  };
  const engine = new Engine();
  engine.state = saved.state;
  engine.deadlines = saved.deadlines;
  engine.sessionId = saved.sessionId;
  engine.lastServerTime = saved.lastServerTime;
  engine.anchored = false;
  const before = engine.state;
  engine.tick();
  if (saved.deadlines && Date.parse(saved.deadlines.lock_at) > Date.now() && engine.state === "LOCKED" && before !== "LOCKED") {
    fail("reboot locked before lock_at");
  }
  const socket = await connect(saved.token);
  await hello(socket, saved.deviceId, engine);
  socket.close();
  finish({ resumed: engine.state, hadSession: saved.sessionId != null });
}

async function releasedBoot() {
  const email = required("TIVNOX_EMAIL");
  const password = required("TIVNOX_PASSWORD");
  const access = await login(email, password);
  const paired = await pair(access, "SIM-released-boot");
  const engine = new Engine();
  const socket = await connect(paired.token);
  await hello(socket, paired.deviceId, engine);
  if (engine.state !== "RELEASED") {
    fail("newly paired simulator was " + engine.state);
  }
  const file = join(tmpdir(), "tivnox-released-boot-" + crypto.randomUUID() + ".json");
  writeFileSync(file, JSON.stringify({ state: engine.state, deadlines: engine.deadlines, lastServerTime: engine.lastServerTime }));
  socket.close();
  const saved = JSON.parse(readFileSync(file, "utf8")) as { state: string };
  try {
    unlinkSync(file);
  } catch {
    // Temp snapshot only.
  }
  if (saved.state !== "RELEASED") {
    fail("boot snapshot was not RELEASED");
  }
  const again = new Engine();
  again.state = saved.state;
  const socket2 = await connect(paired.token);
  await hello(socket2, paired.deviceId, again);
  if (again.state !== "RELEASED") {
    fail("reconnect did not converge to RELEASED");
  }
  socket2.close();
  finish({ boot: "RELEASED", reconnect: again.state });
}

async function offlineLocalRelease() {
  const email = required("TIVNOX_EMAIL");
  const password = required("TIVNOX_PASSWORD");
  const access = await login(email, password);
  const paired = await pair(access, "SIM-local-release");
  const engine = new Engine();
  const socket = await connect(paired.token);
  await hello(socket, paired.deviceId, engine);
  const locked = await fetch(`${base}/api/v1/stations/${paired.stationId}/lock`, {
    method: "POST",
    headers: { authorization: `Bearer ${access}`, "idempotency-key": crypto.randomUUID() }
  });
  if (locked.status !== 202) {
    fail("lock failed " + locked.status);
  }
  const command = await waitCommand(socket, "LOCK_NOW");
  engine.apply(command.payload);
  ack(socket, command.id, "APPLIED");
  socket.close();
  await sleep(30_000);
  engine.state = "RELEASED";
  engine.note("RELEASED");
  const again = await connect(paired.token);
  await hello(again, paired.deviceId, engine);
  again.send({
    v: 1,
    type: "event",
    id: crypto.randomUUID(),
    ts: new Date().toISOString(),
    payload: { name: "local_release" }
  });
  await sleep(400);
  again.close();
  finish({ local_release: true, state: engine.state });
}

async function hold() {
  const created = await fetch(`${base}/api/v1/device/pairing/requests`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      installation_id: crypto.randomUUID(),
      platform: "simulator",
      app_version: "0.1.0",
      capabilities: ["overlay", "local_timer"]
    })
  });
  if (!created.ok) {
    fail("pairing request failed " + created.status);
  }
  const pairing = await created.json() as { pairing_request_id: string; code: string; poll_secret: string };
  console.log("CODE " + pairing.code);
  let token = "";
  let deviceId = "";
  const started = Date.now();
  while (!token && Date.now() - started < 120_000) {
    await sleep(1100);
    const poll = await fetch(`${base}/api/v1/device/pairing/requests/${pairing.pairing_request_id}`, {
      headers: { "x-poll-secret": pairing.poll_secret }
    });
    const body = await poll.json() as { device_token?: string; device_id?: string };
    token = body.device_token ?? "";
    deviceId = body.device_id ?? "";
  }
  if (!token) {
    fail("pairing poll did not return a device token");
  }
  const engine = new Engine();
  const socket = await connect(token);
  await hello(socket, deviceId, engine);
  setInterval(() => {
    socket.send({
      v: 1,
      type: "heartbeat",
      id: crypto.randomUUID(),
      ts: new Date().toISOString(),
      payload: {}
    });
  }, 20_000);
  while (true) {
    try {
      const message = JSON.parse(await socket.next(30_000)) as Envelope;
      if (message.type === "cmd" && message.payload) {
        engine.apply(message.payload);
        ack(socket, message.id, "APPLIED");
      }
    } catch {
      // The next frame may be a heartbeat wait. Stay paired.
    }
  }
}

async function load() {
  const email = required("TIVNOX_EMAIL");
  const password = required("TIVNOX_PASSWORD");
  const access = await login(email, password);
  const wanted = Number(process.env.TIVNOX_LOAD_DEVICES ?? "20");
  const paired: { token: string; deviceId: string; stationId: string }[] = [];
  for (let index = 0; index < wanted; index++) {
    const device = await pairOrStop(access, "LOAD-" + index);
    if (!device) {
      break;
    }
    paired.push(device);
  }
  if (paired.length === 0) {
    fail("no devices paired");
  }
  const sockets: Live[] = [];
  for (const device of paired) {
    const socket = await connect(device.token);
    await hello(socket, device.deviceId, new Engine());
    sockets.push(socket);
  }
  const started = performance.now();
  await start(access, paired[0].stationId);
  await waitCommand(sockets[0], "SESSION_START");
  const commandMs = Math.round(performance.now() - started);
  for (const socket of sockets) {
    socket.close();
  }
  finish({ devices: paired.length, wanted, commandMs });
}

async function pairOrStop(access: string, name: string) {
  const created = await fetch(`${base}/api/v1/device/pairing/requests`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      installation_id: crypto.randomUUID(),
      platform: "simulator",
      app_version: "0.1.0",
      capabilities: ["overlay", "local_timer"]
    })
  });
  if (!created.ok) {
    return null;
  }
  const pairing = await created.json() as { pairing_request_id: string; code: string; poll_secret: string };
  const claimed = await fetch(`${base}/api/v1/stations/pair`, {
    method: "POST",
    headers: { authorization: `Bearer ${access}`, "content-type": "application/json" },
    body: JSON.stringify({ code: pairing.code, name })
  });
  if (!claimed.ok) {
    return null;
  }
  const station = await claimed.json() as { station_id: string };
  let token = "";
  let deviceId = "";
  for (let attempt = 0; attempt < 5 && !token; attempt++) {
    const poll = await fetch(`${base}/api/v1/device/pairing/requests/${pairing.pairing_request_id}`, {
      headers: { "x-poll-secret": pairing.poll_secret }
    });
    const body = await poll.json() as { device_token?: string; device_id?: string };
    token = body.device_token ?? "";
    deviceId = body.device_id ?? "";
  }
  if (!token) {
    return null;
  }
  return { token, deviceId, stationId: station.station_id };
}

async function login(email: string, password: string) {
  const response = await fetch(`${base}/api/v1/auth/login`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ email, password })
  });
  if (!response.ok) {
    fail("login failed " + response.status);
  }
  const body = await response.json() as { access_token: string };
  return body.access_token;
}

async function pair(access: string, name: string) {
  const created = await fetch(`${base}/api/v1/device/pairing/requests`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      installation_id: crypto.randomUUID(),
      platform: "simulator",
      app_version: "0.1.0",
      capabilities: ["overlay", "local_timer"]
    })
  });
  if (!created.ok) {
    fail("pairing request failed " + created.status);
  }
  const pairing = await created.json() as { pairing_request_id: string; code: string; poll_secret: string };
  const claimed = await fetch(`${base}/api/v1/stations/pair`, {
    method: "POST",
    headers: { authorization: `Bearer ${access}`, "content-type": "application/json" },
    body: JSON.stringify({ code: pairing.code, name })
  });
  if (!claimed.ok) {
    fail("pair failed " + claimed.status);
  }
  const station = await claimed.json() as { station_id: string };
  let token = "";
  let deviceId = "";
  for (let attempt = 0; attempt < 5 && !token; attempt++) {
    const poll = await fetch(`${base}/api/v1/device/pairing/requests/${pairing.pairing_request_id}`, {
      headers: { "x-poll-secret": pairing.poll_secret }
    });
    const body = await poll.json() as { device_token?: string; device_id?: string };
    token = body.device_token ?? "";
    deviceId = body.device_id ?? "";
  }
  if (!token) {
    fail("pairing poll did not return a device token");
  }
  return { token, deviceId, stationId: station.station_id };
}

async function start(access: string, stationId: string) {
  const response = await fetch(`${base}/api/v1/stations/${stationId}/sessions`, {
    method: "POST",
    headers: {
      authorization: `Bearer ${access}`,
      "content-type": "application/json",
      "idempotency-key": crypto.randomUUID()
    },
    body: JSON.stringify({ paid_minutes: 1, grace_minutes: 1 })
  });
  if (response.status !== 202) {
    fail("start failed " + response.status + " " + await response.text());
  }
}

async function station(access: string, stationId: string) {
  const response = await fetch(`${base}/api/v1/stations/${stationId}`, {
    headers: { authorization: `Bearer ${access}` }
  });
  if (!response.ok) {
    fail("station read failed " + response.status);
  }
  return await response.json() as { pending_command: unknown };
}

function connect(token: string) {
  return new Promise<Live>((resolve, reject) => {
    const socket = new WebSocket(base.replace(/^http/, "ws") + "/ws/device", {
      headers: { authorization: `Bearer ${token}` }
    });
    const queue: string[] = [];
    let wait: ((value: string) => void) | null = null;
    socket.on("message", (data: Buffer) => {
      const text = data.toString();
      validate(JSON.parse(text));
      if (wait) {
        const current = wait;
        wait = null;
        current(text);
      } else {
        queue.push(text);
      }
    });
    socket.once("unexpected-response", (_request: unknown, response: { statusCode: number }) => {
      reject(Object.assign(new Error("status " + response.statusCode), { statusCode: response.statusCode }));
    });
    socket.once("error", () => reject(new Error("socket error")));
    socket.once("open", () => {
      resolve({
        send(message: Envelope) {
          validate(message);
          socket.send(JSON.stringify(message));
        },
        next(ms: number) {
          const queued = queue.shift();
          if (queued) {
            return Promise.resolve(queued);
          }
          return new Promise((resolveNext, rejectNext) => {
            const timer = setTimeout(() => {
              wait = null;
              rejectNext(new Error("timeout"));
            }, ms);
            wait = (value) => {
              clearTimeout(timer);
              wait = null;
              resolveNext(value);
            };
          });
        },
        close() {
          socket.close();
        }
      });
    });
  });
}

async function hello(socket: Live, deviceId: string, engine: Engine) {
  socket.send({
    v: 1,
    type: "hello",
    id: crypto.randomUUID(),
    ts: new Date().toISOString(),
    payload: {
      device_id: deviceId,
      app_version: "0.1.0",
      capabilities: ["overlay", "local_timer"],
      state: engine.state,
      session: engine.sessionId
    }
  });
  const message = JSON.parse(await socket.next(5000)) as Envelope;
  if (message.type !== "hello_ack") {
    fail("expected hello_ack");
  }
  engine.lastServerTime = Date.parse(String(message.payload.server_time));
  engine.anchorServer = engine.lastServerTime;
  engine.anchorElapsed = performance.now();
  engine.anchored = true;
  const session = message.payload.session as { id?: string; start_at?: string; paid_end_at?: string; lock_at?: string } | null;
  engine.apply({ cmd: "SYNC", state: message.payload.state, session });
}

async function waitCommand(socket: Live, cmd: string) {
  const started = Date.now();
  while (Date.now() - started < 8000) {
    const message = JSON.parse(await socket.next(8000)) as Envelope;
    if (message.type === "cmd" && message.payload && message.payload.cmd === cmd) {
      return { id: message.id, payload: message.payload };
    }
  }
  fail("did not receive " + cmd);
}

function ack(socket: Live, ref: string, result: string, reason?: string) {
  socket.send({
    v: 1,
    type: "ack",
    id: crypto.randomUUID(),
    ts: new Date().toISOString(),
    payload: reason ? { ref, result, reason } : { ref, result }
  });
}

async function until(engine: Engine, state: string, budgetMs: number) {
  const started = Date.now();
  while (engine.state !== state) {
    if (Date.now() - started > budgetMs) {
      fail("state stayed " + engine.state + " waiting for " + state + " saw " + engine.seen.join(","));
    }
    engine.tick();
    await sleep(100);
  }
}

function validate(message: Envelope) {
  for (const key of schema.required) {
    if (!(key in message)) {
      fail("message missing " + key);
    }
  }
  if (schema.additionalProperties === false) {
    for (const key of Object.keys(message)) {
      if (!schema.properties || !(key in (schema as { properties: object }).properties)) {
        fail("message has unknown field " + key);
      }
    }
  }
  if (message.v !== schema.properties.v.const) {
    fail("message version");
  }
  if (message.payload === null || typeof message.payload !== "object") {
    fail("payload");
  }
}

function finish(extra: Record<string, unknown>): never {
  console.log("RESULT " + JSON.stringify({ scenario, ok: true, ...extra }));
  process.exit(0);
}

function fail(message: string): never {
  console.log("RESULT " + JSON.stringify({ scenario, ok: false, error: message }));
  process.exit(1);
}

function argument(name: string) {
  const index = process.argv.indexOf(name);
  const value = index >= 0 ? process.argv[index + 1] : "";
  if (!value) {
    fail("missing " + name);
  }
  return value;
}

function required(name: string) {
  const value = process.env[name];
  if (!value) {
    fail("missing " + name);
  }
  return value;
}

function sleep(ms: number) {
  return new Promise((resolvePromise) => setTimeout(resolvePromise, ms));
}
