import WebSocket from "ws";

const base = process.env.TIVNOX_BASE_URL ?? "http://127.0.0.1:8080";
const email = process.env.TIVNOX_EMAIL;
const password = process.env.TIVNOX_PASSWORD;
const name = process.env.TIVNOX_STATION_NAME ?? "SIM-01";

if (!email || !password) {
  console.error("Set TIVNOX_EMAIL and TIVNOX_PASSWORD for an owner account.");
  process.exit(1);
}

const login = await fetch(`${base}/api/v1/auth/login`, {
  method: "POST",
  headers: { "content-type": "application/json" },
  body: JSON.stringify({ email, password })
});
if (!login.ok) {
  console.error("login failed", login.status);
  process.exit(1);
}
const access = (await login.json()).access_token;

const installationId = crypto.randomUUID();
const created = await fetch(`${base}/api/v1/device/pairing/requests`, {
  method: "POST",
  headers: { "content-type": "application/json" },
  body: JSON.stringify({
    installation_id: installationId,
    platform: "simulator",
    app_version: "0.1.0",
    capabilities: ["overlay", "local_timer"]
  })
});
const pairing = await created.json();
const claimed = await fetch(`${base}/api/v1/stations/pair`, {
  method: "POST",
  headers: { authorization: `Bearer ${access}`, "content-type": "application/json" },
  body: JSON.stringify({ code: pairing.code, name })
});
if (!claimed.ok) {
  console.error("pair failed", claimed.status);
  process.exit(1);
}

let token;
for (let attempt = 0; attempt < 5 && !token; attempt++) {
  const poll = await fetch(`${base}/api/v1/device/pairing/requests/${pairing.pairing_request_id}`, {
    headers: { "x-poll-secret": pairing.poll_secret }
  });
  const body = await poll.json();
  token = body.device_token;
}
if (!token) {
  console.error("pairing poll did not return a device token");
  process.exit(1);
}

const socket = new WebSocket(base.replace(/^http/, "ws") + "/ws/device", {
  headers: { authorization: `Bearer ${token}` }
});
socket.addEventListener("open", () => {
  const hello = {
    v: 1,
    type: "hello",
    id: crypto.randomUUID(),
    ts: new Date().toISOString(),
    payload: {
      device_id: installationId,
      app_version: "0.1.0",
      capabilities: ["overlay", "local_timer"],
      state: "LOCKED",
      session: null
    }
  };
  socket.send(JSON.stringify(hello));
  setInterval(() => {
    socket.send(JSON.stringify({
      v: 1,
      type: "heartbeat",
      id: crypto.randomUUID(),
      ts: new Date().toISOString(),
      payload: {}
    }));
  }, 30000);
  console.log("paired and online");
});
socket.addEventListener("message", (event) => {
  const message = JSON.parse(event.data);
  if (message.type === "cmd" && message.payload && message.payload.cmd === "UNPAIR") {
    console.log("unpaired");
    socket.close();
  }
});
socket.addEventListener("error", () => {
  console.error("device socket failed");
  process.exit(1);
});
