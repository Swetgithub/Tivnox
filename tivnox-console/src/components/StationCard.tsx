import { BorderBeam } from "./fx/BorderBeam";
import { MagicCard } from "./fx/MagicCard";
import { StatusPulse } from "./fx/StatusPulse";
import { chipLabel, shortLine } from "../lib/stations";
import { t } from "../lib/strings";
import type { StationView } from "../lib/types";
import { StatusChip } from "./ui";

const GLOW: Record<string, string> = {
  RUNNING: "#3dbe7a",
  GRACE: "#e2b15a",
  EXPIRED: "#e09a94",
  RELEASED: "#2bb3a3",
  LOCKED: "#7b78e0",
  OFFLINE: "#8b93a1",
  NO_DEVICE: "#8a8f99",
  STARTING: "#9eb8d4",
};

export function StationCard({
  station,
  now,
  onOpen,
  beam,
}: {
  station: StationView;
  now: number;
  onOpen: () => void;
  beam?: boolean;
}) {
  const label = chipLabel(station.view_state);
  const color = GLOW[station.view_state] ?? "#8a8f99";
  return (
    <MagicCard>
      <button
        type="button"
        className="card station-card"
        data-state={station.view_state}
        onClick={onOpen}
        aria-label={t.openStation.replace("{name}", station.name)}
        style={{ ["--beam" as string]: color }}
      >
        {beam ? <BorderBeam color={color} /> : null}
        <div className="station-card-top">
          <strong className="station-name">
            <StatusPulse active={station.view_state === "RUNNING"} /> {station.name}
          </strong>
          <StatusChip state={station.view_state} label={label} />
        </div>
        <p className="muted station-line">{shortLine(station, now)}</p>
        <p className="station-control">
          {station.control_level === "FULL" ? t.fullControl : t.basicControl}
        </p>
      </button>
    </MagicCard>
  );
}
