import { useRef, type PointerEvent, type ReactNode } from "react";
import { usePrefersReducedMotion } from "./motion";

export function MagicCard({ children, className = "" }: { children: ReactNode; className?: string }) {
  const reduced = usePrefersReducedMotion();
  const ref = useRef<HTMLDivElement>(null);
  function move(event: PointerEvent<HTMLDivElement>) {
    if (reduced || !ref.current) {
      return;
    }
    const box = ref.current.getBoundingClientRect();
    ref.current.style.setProperty("--spot-x", `${event.clientX - box.left}px`);
    ref.current.style.setProperty("--spot-y", `${event.clientY - box.top}px`);
  }
  return (
    <div ref={ref} className={`fx-spot ${className}`} onPointerMove={move}>
      {children}
    </div>
  );
}
