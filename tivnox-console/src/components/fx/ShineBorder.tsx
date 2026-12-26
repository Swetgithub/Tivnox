import type { ReactNode } from "react";

export function ShineBorder({ children, className = "" }: { children: ReactNode; className?: string }) {
  return <div className={`fx-shine ${className}`}>{children}</div>;
}
