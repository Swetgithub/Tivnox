import { chipLabel, shortLine } from "../lib/stations";
import { t } from "../lib/strings";
import type { StationView } from "../lib/types";
import { StatusChip } from "./ui";

export function StationCard({ station, now, onOpen }: { station: StationView; now: number; onOpen: () => void }) {
  const label = chipLabel(station.view_state);
  return (
    <button
      type="button"
      className="card rounded-2xl p-4 text-left"
      data-state={station.view_state}
      onClick={onOpen}
      aria-label={t.openStation.replace("{name}", station.name)}
    >
      <div className="flex items-start justify-between gap-3">
        <strong>{station.name}</strong>
        <StatusChip state={station.view_state} label={label} />
      </div>
      <p className="muted mt-3 text-sm">{shortLine(station, now)}</p>
      <p className="mt-3 text-xs tracking-wide uppercase">
        {station.control_level === "FULL" ? t.fullControl : t.basicControl}
      </p>
    </button>
  );
}
