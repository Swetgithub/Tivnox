import type { ReactNode } from "react";

export function BentoGrid({ children }: { children: ReactNode }) {
  return <div className="bento">{children}</div>;
}

export function BentoTile({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="panel glass-card bento-tile">
      <p className="muted text-sm">{label}</p>
      <p className="mt-2 text-2xl">{children}</p>
    </div>
  );
}
