import { useQuery } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { useOutletContext, useSearchParams } from "react-router";
import type { ShellContext } from "../../app/Shell";
import { StationCard } from "../../components/StationCard";
import { StateBlock } from "../../components/ui";
import { AddStationDialog } from "../pairing/AddStationDialog";
import { StationDetail } from "./StationDetail";
import { api } from "../../lib/api";
import { t } from "../../lib/strings";
import { syncedNow } from "../../lib/time";
import { useMe } from "../auth/session";

export function MasterPage() {
  const me = useMe();
  const { live } = useOutletContext<ShellContext>();
  const stations = useQuery({ queryKey: ["stations"], queryFn: () => api.stations() });
  const [params, setParams] = useSearchParams();
  const [addOpen, setAddOpen] = useState(false);
  const [now, setNow] = useState(() => syncedNow());
  useEffect(() => {
    const id = window.setInterval(() => setNow(syncedNow()), 1000);
    return () => window.clearInterval(id);
  }, []);
  const selected = params.get("station");

  if (stations.isPending) {
    return <StateBlock title={t.loading} />;
  }
  if (stations.isError) {
    return <StateBlock title={t.genericError} action={{ label: t.retry, onClick: () => void stations.refetch() }} />;
  }
  const items = stations.data.items;
  return (
    <div>
      <div className="mb-4 flex items-center justify-between gap-3">
        <p className="muted text-sm">{live === "live" ? t.live : t.reconnecting}</p>
        {me.role === "OWNER" ? (
          <button className="btn" type="button" onClick={() => setAddOpen(true)}>
            {t.addStation}
          </button>
        ) : null}
      </div>
      {items.length === 0 ? (
        <div className="panel rounded-2xl p-8">
          <h2 className="text-lg">{t.noStations}</h2>
          <ol className="mt-4 space-y-2 text-sm">
            <li>{t.pairStep1}</li>
            <li>{t.pairStep2}</li>
            <li>{t.pairStep3}</li>
          </ol>
        </div>
      ) : (
        <div className="grid-stations">
          {items.map((station) => (
            <StationCard
              key={station.id}
              station={station}
              now={now}
              onOpen={() => setParams({ station: station.id })}
            />
          ))}
        </div>
      )}
      <AddStationDialog open={addOpen} onOpenChange={setAddOpen} stations={items} />
      {selected ? <StationDetail id={selected} live={live === "live"} now={now} onClose={() => setParams({})} /> : null}
    </div>
  );
}
