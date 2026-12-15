import { api } from "./api";
import { noteServerTime } from "./time";
import type { ConsoleEvent } from "./types";

export type LiveStatus = "connecting" | "live" | "reconnecting";

export function openConsoleSocket(handlers: {
  onEvent: (event: ConsoleEvent) => void;
  onStatus: (status: LiveStatus) => void;
}): { close: () => void } {
  let closed = false;
  let socket: WebSocket | null = null;
  let attempt = 0;
  let timer = 0;

  const connect = async () => {
    if (closed) {
      return;
    }
    handlers.onStatus(attempt === 0 ? "connecting" : "reconnecting");
    let ticket: string;
    try {
      ticket = (await api.ticket()).ticket;
    } catch {
      schedule();
      return;
    }
    const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
    const ws = new WebSocket(`${protocol}//${window.location.host}/ws/console?ticket=${encodeURIComponent(ticket)}`);
    socket = ws;
    ws.onopen = () => {
      attempt = 0;
      handlers.onStatus("live");
    };
    ws.onmessage = (event) => {
      try {
        const body = JSON.parse(String(event.data)) as ConsoleEvent;
        if (body.type === "station.updated") {
          noteServerTime(body.station.server_time);
        }
        if (body.type === "server.hello") {
          noteServerTime(body.payload?.server_time);
        }
        handlers.onEvent(body);
      } catch {
        // Ignore a frame that is not JSON. The next station fetch resyncs.
      }
    };
    ws.onclose = () => {
      if (!closed) {
        schedule();
      }
    };
  };

  const schedule = () => {
    attempt += 1;
    handlers.onStatus("reconnecting");
    const delay = Math.min(1000 * 2 ** Math.min(attempt, 4), 15000);
    timer = window.setTimeout(() => void connect(), delay);
  };

  void connect();
  return {
    close() {
      closed = true;
      window.clearTimeout(timer);
      socket?.close();
    },
  };
}
