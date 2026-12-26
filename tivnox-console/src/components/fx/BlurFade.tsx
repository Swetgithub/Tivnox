import type { ReactNode } from "react";

export function BlurFade({ children, delay = 0, className = "" }: { children: ReactNode; delay?: number; className?: string }) {
  return (
    <div className={`fx-fade ${className}`} style={{ ["--fade-delay" as string]: `${delay}ms` }}>
      {children}
    </div>
  );
}
