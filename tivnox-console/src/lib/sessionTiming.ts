/** Remaining and extra time come only from server timestamps. */
export type SessionTimes = {
  start_at: string;
  paid_end_at: string;
  lock_at: string;
};

export type SessionTiming = {
  paidMs: number;
  extraMs: number;
  elapsedMs: number;
  paidRemainingMs: number;
  extraRemainingMs: number;
};

export function sessionTiming(session: SessionTimes, now: number): SessionTiming {
  const start = Date.parse(session.start_at);
  const paidEnd = Date.parse(session.paid_end_at);
  const lock = Date.parse(session.lock_at);
  const paidMs = Math.max(0, paidEnd - start);
  const extraMs = Math.max(0, lock - paidEnd);
  const elapsedMs = Number.isFinite(start) ? Math.max(0, now - start) : 0;
  const paidRemainingMs = Number.isFinite(paidEnd) ? Math.max(0, paidEnd - now) : 0;
  let extraRemainingMs = 0;
  if (Number.isFinite(lock) && Number.isFinite(paidEnd)) {
    extraRemainingMs = now < paidEnd ? extraMs : Math.max(0, lock - now);
  }
  return { paidMs, extraMs, elapsedMs, paidRemainingMs, extraRemainingMs };
}
