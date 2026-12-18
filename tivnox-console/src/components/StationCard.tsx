import { chipLabel, shortLine } from "../lib/stations";
import { t } from "../lib/strings";
import type { StationView } from "../lib/types";
import { StatusChip } from "./ui";

export function StationCard({ station, now, onOpen }: { station: StationView; now: number; onOpen: () => void }) {
  const label = chipLabel(station.view_state);
  return (
    <button
      type="button"
      className="card station-card"
      data-state={station.view_state}
      onClick={onOpen}
      aria-label={t.openStation.replace("{name}", station.name)}
    >
      <div className="station-card-top">
        <strong className="station-name">{station.name}</strong>
        <StatusChip state={station.view_state} label={label} />
      </div>
      <p className="muted station-line">{shortLine(station, now)}</p>
      <p className="station-control">
        {station.control_level === "FULL" ? t.fullControl : t.basicControl}
      </p>
    </button>
  );
}
