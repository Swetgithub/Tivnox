import { useEffect, useState } from "react";
import { usePrefersReducedMotion } from "./motion";

export function NumberTicker({ value }: { value: number }) {
  const reduced = usePrefersReducedMotion();
  const [shown, setShown] = useState(reduced ? value : 0);
  useEffect(() => {
    if (reduced) {
      setShown(value);
      return;
    }
    const start = performance.now();
    const from = shown;
    const delta = value - from;
    let frame = 0;
    const tick = (now: number) => {
      const t = Math.min(1, (now - start) / 400);
      setShown(Math.round(from + delta * t));
      if (t < 1) {
        frame = requestAnimationFrame(tick);
      }
    };
    frame = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frame);
  }, [reduced, value]);
  return <span className="fx-ticker">{shown}</span>;
}
