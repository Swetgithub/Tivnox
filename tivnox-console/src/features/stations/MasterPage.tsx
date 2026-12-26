import { useQuery } from "@tanstack/react-query";
import { useEffect, useMemo, useState } from "react";
import { useOutletContext, useSearchParams } from "react-router";
import type { ShellContext } from "../../app/Shell";
import { BentoGrid, BentoTile } from "../../components/fx/BentoGrid";
import { BlurFade } from "../../components/fx/BlurFade";
import { NumberTicker } from "../../components/fx/NumberTicker";
import { StationCard } from "../../components/StationCard";
import { StateBlock } from "../../components/ui";
import { AddStationDialog } from "../pairing/AddStationDialog";
import { StationDetail } from "./StationDetail";
import { api } from "../../lib/api";
import { chipLabel } from "../../lib/stations";
import { t } from "../../lib/strings";
import { syncedNow } from "../../lib/time";
import { VIEW_STATES, type ViewState } from "../../lib/types";
import { useMe } from "../auth/session";

export function MasterPage() {
  const me = useMe();
  const { live } = useOutletContext<ShellContext>();
  const stations = useQuery({ queryKey: ["stations"], queryFn: () => api.stations(), enabled: me.role !== "PLATFORM_ADMIN" });
  const [params, setParams] = useSearchParams();
  const [addOpen, setAddOpen] = useState(false);
  const [now, setNow] = useState(() => syncedNow());
  const [search, setSearch] = useState("");
  const [filter, setFilter] = useState<ViewState | "ALL">("ALL");
  useEffect(() => {
    const id = window.setInterval(() => setNow(syncedNow()), 1000);
    return () => window.clearInterval(id);
  }, []);
  const selected = params.get("station");
  const items = stations.data?.items ?? [];
  const visible = useMemo(() => {
    const needle = search.trim().toLowerCase();
    return items.filter((station) => {
      if (filter !== "ALL" && station.view_state !== filter) {
        return false;
      }
      return needle.length === 0 || station.name.toLowerCase().includes(needle);
    });
  }, [filter, items, search]);

  if (me.role === "PLATFORM_ADMIN") {
    return <StateBlock title={t.forbidden} />;
  }
  if (stations.isPending) {
    return (
      <div className="skeleton-grid" aria-busy="true">
        <div className="skeleton" />
        <div className="skeleton" />
        <div className="skeleton" />
      </div>
    );
  }
  if (stations.isError) {
    return <StateBlock title={t.genericError} action={{ label: t.retry, onClick: () => void stations.refetch() }} />;
  }
  const running = items.filter((station) => station.view_state === "RUNNING").length;
  const extra = items.filter((station) => station.view_state === "GRACE").length;
  const offline = items.filter((station) => station.view_state === "OFFLINE").length;
  let beams = 0;
  return (
    <div>
      <BentoGrid>
        <BentoTile label={t.navStations}><NumberTicker value={items.length} /></BentoTile>
        <BentoTile label={t.chipRunning}><NumberTicker value={running} /></BentoTile>
        <BentoTile label={t.chipGrace}><NumberTicker value={extra} /></BentoTile>
        <BentoTile label={t.chipOffline}><NumberTicker value={offline} /></BentoTile>
        <BentoTile label={t.validUntil}>{me.validUntil ? me.validUntil.slice(0, 10) : "—"}</BentoTile>
      </BentoGrid>
      <div className="toolbar">
        <p className="muted text-sm">{live === "live" ? t.live : t.reconnecting}</p>
        {me.role === "OWNER" ? (
          <button className="btn shimmer" type="button" onClick={() => setAddOpen(true)}>
            {t.addStation}
          </button>
        ) : null}
      </div>
      {items.length > 0 ? (
        <div className="filters">
          <label className="field">
            <span>{t.searchStations}</span>
            <input value={search} onChange={(event) => setSearch(event.target.value)} />
          </label>
          <label className="field">
            <span>{t.filterStations}</span>
            <select value={filter} onChange={(event) => setFilter(event.target.value as ViewState | "ALL")}>
              <option value="ALL">{t.filterAll}</option>
              {VIEW_STATES.map((state) => (
                <option key={state} value={state}>{chipLabel(state)}</option>
              ))}
            </select>
          </label>
        </div>
      ) : null}
      {items.length === 0 ? (
        <div className="panel empty-state">
          <h2 className="text-lg">{t.noStations}</h2>
          <ol className="mt-4 space-y-2 text-sm">
            <li>{t.pairStep1}</li>
            <li>{t.pairStep2}</li>
            <li>{t.pairStep3}</li>
          </ol>
        </div>
      ) : visible.length === 0 ? (
        <StateBlock title={t.noMatchingStations} />
      ) : (
        <div className="grid-stations">
          {visible.map((station, index) => {
            const wantBeam = station.view_state === "RUNNING" && beams < 11;
            if (wantBeam) {
              beams += 1;
            }
            return (
              <BlurFade key={station.id} delay={Math.min(index, 8) * 40}>
                <StationCard
                  station={station}
                  now={now}
                  beam={wantBeam}
                  onOpen={() => setParams({ station: station.id })}
                />
              </BlurFade>
            );
          })}
        </div>
      )}
      <AddStationDialog open={addOpen} onOpenChange={setAddOpen} stations={items} />
      {selected ? <StationDetail id={selected} live={live === "live"} now={now} onClose={() => setParams({})} /> : null}
    </div>
  );
}
