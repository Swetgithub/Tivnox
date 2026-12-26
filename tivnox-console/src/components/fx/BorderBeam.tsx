import type { CSSProperties } from "react";
import { usePrefersReducedMotion } from "./motion";

export function BorderBeam({ color = "#8fbfa2" }: { color?: string }) {
  const reduced = usePrefersReducedMotion();
  if (reduced) {
    return null;
  }
  return <span className="fx-beam" style={{ "--beam": color } as CSSProperties} aria-hidden="true" />;
}
