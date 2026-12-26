export function StatusPulse({ active }: { active: boolean }) {
  if (!active) {
    return null;
  }
  return <span className="fx-pulse" aria-hidden="true" />;
}
