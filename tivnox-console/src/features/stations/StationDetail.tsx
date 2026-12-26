import * as Dialog from "@radix-ui/react-dialog";
import * as Label from "@radix-ui/react-label";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { ConfirmDialog } from "../../components/ConfirmDialog";
import { StatusChip, StateBlock } from "../../components/ui";
import { ApiError, api } from "../../lib/api";
import { PENDING_TIMEOUT_MS } from "../../lib/pending";
import { canExtend, canLock, canRelease, canStart, chipLabel, healthLabel } from "../../lib/stations";
import { sessionTiming } from "../../lib/sessionTiming";
import { t } from "../../lib/strings";
import { formatClock, formatDateTime, formatDuration, formatRemaining } from "../../lib/time";
import type { CommandResult, SessionView } from "../../lib/types";
import { useMe } from "../auth/session";

const PRESETS = [
  { minutes: 30, label: t.preset30 },
  { minutes: 60, label: t.preset60 },
  { minutes: 90, label: t.preset90 },
  { minutes: 120, label: t.preset120 },
] as const;

export function StationDetail({
  id,
  live,
  now,
  onClose,
}: {
  id: string;
  live: boolean;
  now: number;
  onClose: () => void;
}) {
  const me = useMe();
  const queryClient = useQueryClient();
  const station = useQuery({ queryKey: ["station", id], queryFn: () => api.station(id) });
  const history = useQuery({ queryKey: ["history", id], queryFn: () => api.history(id) });
  const settings = useQuery({
    queryKey: ["settings"],
    queryFn: () => api.settings(),
    enabled: me.role === "OWNER",
  });
  const [preset, setPreset] = useState(60);
  const [custom, setCustom] = useState("");
  const [grace, setGrace] = useState<number | null>(null);
  const [extendBy, setExtendBy] = useState(15);
  const [extendCustom, setExtendCustom] = useState("");
  const [pendingId, setPendingId] = useState<string | null>(null);
  const [pendingTimedOut, setPendingTimedOut] = useState(false);
  const [lastResult, setLastResult] = useState<CommandResult | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const [lockOpen, setLockOpen] = useState(false);
  const [releaseOpen, setReleaseOpen] = useState(false);
  const [unlinkOpen, setUnlinkOpen] = useState(false);
  const [typedName, setTypedName] = useState("");
  const [rename, setRename] = useState("");
  const commandState = useQuery<CommandResult>({
    queryKey: ["command-result", pendingId ?? "idle"],
    queryFn: () => Promise.reject(new Error("result arrives on the live stream")),
    enabled: false,
  });
  const command = pendingId ? commandState.data : undefined;
  const waiting = pendingId != null && command == null && !pendingTimedOut;

  useEffect(() => {
    if (!command) {
      return;
    }
    setLastResult(command);
    setPendingId(null);
    setPendingTimedOut(false);
    void station.refetch();
    void queryClient.invalidateQueries({ queryKey: ["stations"] });
  }, [command, queryClient, station]);

  useEffect(() => {
    if (!pendingId) {
      return;
    }
    const timer = window.setTimeout(() => {
      setPendingTimedOut(true);
      setPendingId(null);
      void station.refetch();
      void queryClient.invalidateQueries({ queryKey: ["stations"] });
    }, PENDING_TIMEOUT_MS);
    return () => window.clearTimeout(timer);
  }, [pendingId, queryClient, station]);

  const start = useMutation({
    mutationFn: () => {
      const view = station.data;
      if (!view) {
        throw new Error("missing");
      }
      const paid = custom.trim() ? Number(custom) : preset;
      const extra = grace ?? settings.data?.default_grace_minutes ?? 10;
      if (!Number.isInteger(paid) || paid < 1 || paid > 720 || !Number.isInteger(extra) || extra < 0 || extra > 60) {
        throw new ApiError(400, "VALIDATION", t.validation);
      }
      return api.start(view.id, paid, extra, crypto.randomUUID());
    },
    onSuccess: async (body) => {
      setLastResult(null);
      setPendingTimedOut(false);
      setPendingId(body.command_id);
      queryClient.setQueryData(["station", id], body.station);
      await queryClient.invalidateQueries({ queryKey: ["station", id] });
      await queryClient.invalidateQueries({ queryKey: ["stations"] });
    },
  });
  const extend = useMutation({
    mutationFn: () => {
      const minutes = extendCustom.trim() ? Number(extendCustom) : extendBy;
      if (!Number.isInteger(minutes) || minutes < 1 || minutes > 720) {
        throw new ApiError(400, "VALIDATION", t.validation);
      }
      return api.extend(id, minutes, crypto.randomUUID());
    },
    onSuccess: async (body) => {
      setLastResult(null);
      setPendingTimedOut(false);
      setPendingId(body.command_id);
      const minutes = extendCustom.trim() ? Number(extendCustom) : extendBy;
      setToast(t.extendedToast.replace("{n}", String(minutes)));
      queryClient.setQueryData(["station", id], body.station);
      await queryClient.invalidateQueries({ queryKey: ["station", id] });
      await queryClient.invalidateQueries({ queryKey: ["stations"] });
    },
  });
  const lock = useMutation({
    mutationFn: () => api.lock(id, crypto.randomUUID()),
    onSuccess: async (body) => {
      setLockOpen(false);
      setLastResult(null);
      setPendingTimedOut(false);
      setPendingId(body.command_id);
      queryClient.setQueryData(["station", id], body.station);
      await queryClient.invalidateQueries({ queryKey: ["station", id] });
      await queryClient.invalidateQueries({ queryKey: ["stations"] });
    },
  });
  const release = useMutation({
    mutationFn: () => api.release(id, crypto.randomUUID()),
    onSuccess: async (body) => {
      setReleaseOpen(false);
      setLastResult(null);
      setPendingTimedOut(false);
      setPendingId(body.command_id);
      queryClient.setQueryData(["station", id], body.station);
      await queryClient.invalidateQueries({ queryKey: ["station", id] });
      await queryClient.invalidateQueries({ queryKey: ["stations"] });
    },
  });
  const renameMutation = useMutation({
    mutationFn: () => api.rename(id, rename),
    onSuccess: async (body) => {
      queryClient.setQueryData(["station", id], body);
      await queryClient.invalidateQueries({ queryKey: ["stations"] });
    },
  });
  const unlink = useMutation({
    mutationFn: () => api.unlink(id),
    onSuccess: async () => {
      setUnlinkOpen(false);
      await queryClient.invalidateQueries({ queryKey: ["stations"] });
      await queryClient.invalidateQueries({ queryKey: ["station", id] });
    },
  });

  const view = station.data;
  const graceValue = grace ?? settings.data?.default_grace_minutes ?? 10;
  const startGate = view ? canStart(view, live, waiting) : { ok: false as const, reason: t.loading };
  const extendGate = view ? canExtend(view, live, waiting) : { ok: false as const, reason: t.loading };
  const lockGate = view ? canLock(view, live, waiting) : { ok: false as const, reason: t.loading };
  const releaseGate = view ? canRelease(view, live, waiting) : { ok: false as const, reason: t.loading };
  const healthFailed = view?.device_health?.failed ?? [];

  return (
    <Dialog.Root open onOpenChange={(open) => { if (!open) onClose(); }}>
      <Dialog.Portal>
        <Dialog.Overlay className="fixed inset-0 z-20 bg-black/40" />
        <Dialog.Content className="sheet station-sheet fixed inset-y-0 right-0 z-30 w-full overflow-y-auto p-5 md:max-w-md">
          <div className="flex items-start justify-between gap-3">
            <Dialog.Title className="text-xl">{view?.name ?? t.stationDetail}</Dialog.Title>
            <Dialog.Close className="btn secondary" type="button">{t.close}</Dialog.Close>
          </div>
          {station.isPending ? <p className="mt-6">{t.loading}</p> : null}
          {station.isError ? (
            <StateBlock title={t.genericError} action={{ label: t.retry, onClick: () => void station.refetch() }} />
          ) : null}
          {view ? (
            <div className="mt-4 space-y-5">
              <div className="flex flex-wrap items-center gap-2">
                <StatusChip state={view.view_state} label={chipLabel(view.view_state)} />
                <span className="text-xs uppercase">{view.control_level === "FULL" ? t.fullControl : t.basicControl}</span>
                <span className="text-sm">{view.device?.online ? t.online : t.offlineDot}</span>
              </div>
              <p className="muted text-sm">
                {view.device?.last_seen_at ? formatDateTime(view.device.last_seen_at) : t.lastSeenUnknown}
                {" · "}
                {view.device?.app_version ? t.appVersion.replace("{version}", view.device.app_version) : t.appVersionUnknown}
              </p>
              {view.session ? (
                <SessionTimes session={view.session} now={now} />
              ) : (
                <p className="muted text-sm">{t.noSession}</p>
              )}
              <section>
                <h3 className="mb-2 text-sm">{t.startSession}</h3>
                <div className="flex flex-wrap gap-2">
                  {PRESETS.map((item) => (
                    <button key={item.minutes} className={preset === item.minutes && !custom ? "btn" : "btn secondary"} type="button" onClick={() => { setPreset(item.minutes); setCustom(""); }}>
                      {item.label}
                    </button>
                  ))}
                </div>
                <div className="mt-3 grid grid-cols-2 gap-3">
                  <label className="field text-sm">
                    {t.customMinutes}
                    <input inputMode="numeric" value={custom} onChange={(event) => setCustom(event.target.value)} />
                  </label>
                  <label className="field text-sm">
                    {t.graceMinutes}
                    <input inputMode="numeric" value={String(graceValue)} onChange={(event) => setGrace(Number(event.target.value))} />
                  </label>
                </div>
                <button className="btn mt-3" type="button" disabled={!startGate.ok || start.isPending} onClick={() => start.mutate()}>
                  {waiting && start.isSuccess ? t.pending : t.startSession}
                </button>
                {!startGate.ok ? <p className="muted mt-2 text-sm">{startGate.reason}</p> : null}
              </section>
              <section>
                <h3 className="mb-2 text-sm">{t.extend}</h3>
                <div className="flex flex-wrap gap-2">
                  {[15, 30, 60].map((minutes) => (
                    <button key={minutes} className={extendBy === minutes && !extendCustom ? "btn" : "btn secondary"} type="button" onClick={() => { setExtendBy(minutes); setExtendCustom(""); }}>
                      {minutes === 15 ? t.extend15 : minutes === 30 ? t.extend30 : t.extend60}
                    </button>
                  ))}
                </div>
                <label className="field mt-3 text-sm">
                  {t.extendCustom}
                  <input inputMode="numeric" value={extendCustom} onChange={(event) => setExtendCustom(event.target.value)} />
                </label>
                <button className="btn mt-3" type="button" disabled={!extendGate.ok || extend.isPending} onClick={() => extend.mutate()}>
                  {waiting && extend.isSuccess ? t.pending : t.extend}
                </button>
                {!extendGate.ok ? <p className="muted mt-2 text-sm">{extendGate.reason}</p> : null}
              </section>
              <button className="btn secondary" type="button" disabled={!lockGate.ok || lock.isPending} onClick={() => setLockOpen(true)}>
                {waiting && lock.isSuccess ? t.pending : t.lockNow}
              </button>
              {!lockGate.ok ? <p className="muted text-sm">{lockGate.reason}</p> : null}
              <button className="btn secondary" type="button" disabled={!releaseGate.ok || release.isPending} onClick={() => setReleaseOpen(true)}>
                {waiting && release.isSuccess ? t.pending : t.release}
              </button>
              {!releaseGate.ok ? <p className="muted text-sm">{releaseGate.reason}</p> : null}
              <section>
                <h3 className="mb-2 text-sm">{t.deviceHealth}</h3>
                {healthFailed.length === 0 ? (
                  <p className="muted text-sm">{t.deviceHealthOk}</p>
                ) : (
                  <ul className="space-y-1 text-sm">
                    {healthFailed.map((code) => (
                      <li key={code}>{healthLabel(code)}</li>
                    ))}
                  </ul>
                )}
              </section>
              {lastResult ? <p role="status">{resultText(lastResult)}</p> : null}
              {pendingTimedOut ? <p role="alert">{t.pendingTimeout}</p> : null}
              {start.isError || extend.isError || lock.isError || release.isError ? <p role="alert">{t.genericError}</p> : null}
              {toast ? (
                <div className="toast" role="status">
                  <span>{toast}</span>
                  <button className="btn secondary" type="button" onClick={() => setToast(null)}>{t.undo}</button>
                </div>
              ) : null}
              {me.role === "OWNER" ? (
                <section className="space-y-3 border-t border-[var(--line)] pt-4">
                  <label className="field text-sm">
                    {t.newName}
                    <input value={rename} onChange={(event) => setRename(event.target.value)} />
                  </label>
                  <button className="btn secondary" type="button" disabled={!live || rename.trim().length === 0} onClick={() => renameMutation.mutate()}>
                    {t.rename}
                  </button>
                  <button className="btn secondary" type="button" disabled={!live} onClick={() => setUnlinkOpen(true)}>
                    {t.unlink}
                  </button>
                  {renameMutation.error instanceof ApiError && renameMutation.error.code === "NAME_TAKEN" ? <p>{t.nameTaken}</p> : null}
                </section>
              ) : null}
              <section>
                <h3 className="mb-2 text-sm">{t.history}</h3>
                {history.isPending ? <p>{t.loading}</p> : null}
                {history.isError ? <StateBlock title={t.genericError} action={{ label: t.retry, onClick: () => void history.refetch() }} /> : null}
                {history.data && history.data.items.length === 0 ? <p className="muted text-sm">{t.historyEmpty}</p> : null}
                <ul className="space-y-2 text-sm">
                  {history.data?.items.map((item) => (
                    <li key={item.id} className="flex justify-between gap-3">
                      <span>{formatDateTime(item.start_at)}</span>
                      <span>{item.state}</span>
                    </li>
                  ))}
                </ul>
              </section>
            </div>
          ) : null}
          <ConfirmDialog
            open={lockOpen}
            title={t.lockConfirmTitle}
            body={t.lockConfirmBody}
            confirmLabel={t.lockConfirm}
            onOpenChange={setLockOpen}
            confirmDisabled={lock.isPending}
            onConfirm={() => lock.mutate()}
          />
          <ConfirmDialog
            open={releaseOpen}
            title={t.releaseConfirmTitle}
            body={t.releaseConfirmBody}
            confirmLabel={t.releaseConfirm}
            onOpenChange={setReleaseOpen}
            confirmDisabled={release.isPending}
            onConfirm={() => release.mutate()}
          />
          <ConfirmDialog
            open={unlinkOpen}
            title={t.unlinkTitle}
            body={t.unlinkBody}
            confirmLabel={t.unlinkConfirm}
            onOpenChange={setUnlinkOpen}
            confirmDisabled={unlink.isPending || !view || typedName !== view.name}
            onConfirm={() => {
              if (view && typedName === view.name) {
                unlink.mutate();
              }
            }}
          >
            <Label.Root className="mt-4 block text-sm" htmlFor="unlink-name">{t.stationName}</Label.Root>
            <input id="unlink-name" className="mt-2 w-full" value={typedName} onChange={(event) => setTypedName(event.target.value)} />
          </ConfirmDialog>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}

function SessionTimes({ session, now }: { session: SessionView; now: number }) {
  const timing = sessionTiming(session, now);
  return (
    <div className="space-y-4">
      <div
        className="timer-ring"
        style={{
          ["--timer-pct" as string]: `${Math.max(0, Math.min(100, timing.paidMs === 0 ? 0 : (timing.paidRemainingMs / timing.paidMs) * 100))}%`,
        }}
      >
        <strong>{formatRemaining(timing.paidRemainingMs)}</strong>
      </div>
      <dl className="grid grid-cols-2 gap-3 text-sm">
        <div><dt className="muted">{t.startedBy}</dt><dd>{session.started_by ?? "—"}</dd></div>
        <div><dt className="muted">{t.startedAt}</dt><dd>{formatDateTime(session.start_at)}</dd></div>
        <div><dt className="muted">{t.paidTime}</dt><dd>{formatDuration(timing.paidMs / 1000)}</dd></div>
        <div><dt className="muted">{t.extraTime}</dt><dd>{formatDuration(timing.extraMs / 1000)}</dd></div>
        <div><dt className="muted">{t.elapsed}</dt><dd className="tabular">{formatRemaining(timing.elapsedMs)}</dd></div>
        <div><dt className="muted">{t.paidRemaining}</dt><dd className="tabular">{formatRemaining(timing.paidRemainingMs)}</dd></div>
        <div><dt className="muted">{t.extraRemaining}</dt><dd className="tabular">{formatRemaining(timing.extraRemainingMs)}</dd></div>
        <div><dt className="muted">{t.scheduledLock}</dt><dd>{formatClock(session.lock_at)}</dd></div>
      </dl>
    </div>
  );
}

function resultText(command: CommandResult): string {
  if (command.result === "APPLIED") return t.resultApplied;
  if (command.result === "REJECTED") return command.reason ? `${t.resultRejected} ${command.reason}` : t.resultRejected;
  if (command.result === "EXPIRED") return t.resultExpired;
  return t.resultFailed;
}
