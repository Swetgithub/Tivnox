export const PENDING_TIMEOUT_MS = 15_000;

export function pendingExpired(startedAt: number, now: number): boolean {
  return now - startedAt >= PENDING_TIMEOUT_MS;
}
