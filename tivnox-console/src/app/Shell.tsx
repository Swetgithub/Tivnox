import * as Dropdown from "@radix-ui/react-dropdown-menu";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Link, Outlet, useLocation, useNavigate } from "react-router";
import { Banner } from "../components/ui";
import { api } from "../lib/api";
import { summaryLine } from "../lib/stations";
import { t } from "../lib/strings";
import { setAccessToken } from "../lib/token";
import { syncedNow } from "../lib/time";
import { openConsoleSocket, type LiveStatus } from "../lib/ws";
import type { Page, StationView } from "../lib/types";
import { useEffect, useState } from "react";
import { useMe, useTheme } from "../features/auth/session";

export function Shell() {
  const me = useMe();
  const theme = useTheme();
  const navigate = useNavigate();
  const location = useLocation();
  const queryClient = useQueryClient();
  const [live, setLive] = useState<LiveStatus>("connecting");
  const stations = useQuery({
    queryKey: ["stations"],
    queryFn: () => api.stations(),
  });

  useEffect(() => {
    let wasDown = false;
    const link = openConsoleSocket({
      onStatus(status) {
        setLive(status);
        if (status === "reconnecting") {
          wasDown = true;
        }
        if (status === "live" && wasDown) {
          wasDown = false;
          void queryClient.invalidateQueries({ queryKey: ["stations"] });
          void queryClient.invalidateQueries({ queryKey: ["station"] });
        }
      },
      onEvent(event) {
        if (event.type === "station.updated") {
          queryClient.setQueryData<Page<StationView>>(["stations"], (page) => mergeStation(page, event.station));
          queryClient.setQueryData(["station", event.station.id], event.station);
        }
        if (event.type === "station.removed" && event.station_id) {
          queryClient.setQueryData<Page<StationView>>(["stations"], (page) =>
            page ? { ...page, items: page.items.filter((item) => item.id !== event.station_id) } : page,
          );
        }
        if (event.type === "command.result") {
          queryClient.setQueryData(["command-result", event.command_id], event);
          void queryClient.invalidateQueries({ queryKey: ["stations"] });
          void queryClient.invalidateQueries({ queryKey: ["station"] });
        }
      },
    });
    return () => link.close();
  }, [queryClient]);

  async function logout() {
    await api.logout();
    setAccessToken(null);
    queryClient.clear();
    void navigate("/login");
  }

  return (
    <div>
      <a className="skip" href="#main">
        {t.product}
      </a>
      {(me.timeScale ?? 1) !== 1 ? (
        <div className="banner test-mode px-4 py-3 text-sm" role="alert">
          {t.testModeBanner.replace("{n}", String(me.secondsPerOwnerMinute ?? 60 / me.timeScale))}
        </div>
      ) : null}
      {live !== "live" ? <Banner>{t.reconnecting}</Banner> : null}
      <header className="app-header flex flex-wrap items-center justify-between gap-3 border-x-0 border-t-0 px-4 py-3">
        <div>
          <Link className="text-sm tracking-wide" to="/">
            {t.product}
          </Link>
          <h1 className="text-xl">{me.tenantName}</h1>
          {location.pathname !== "/" ? (
            <p className="mt-1 text-sm">
              <Link to="/">{t.backHome}</Link>
            </p>
          ) : null}
          {location.pathname === "/" && stations.data ? (
            <p className="muted text-sm">{summaryLine(stations.data.items)}</p>
          ) : null}
        </div>
        <div className="flex items-center gap-2">
          <button className="btn secondary" type="button" onClick={theme.toggle}>
            {theme.theme === "dark" ? t.themeToLight : t.themeToDark}
          </button>
          <Dropdown.Root>
            <Dropdown.Trigger className="btn secondary" type="button">
              {me.email}
            </Dropdown.Trigger>
            <Dropdown.Portal>
              <Dropdown.Content className="panel z-20 min-w-44 rounded-xl p-1" sideOffset={8}>
                <Dropdown.Item className="block rounded-lg px-3 py-2 outline-none" asChild>
                  <Link to="/staff">{t.staff}</Link>
                </Dropdown.Item>
                <Dropdown.Item className="block rounded-lg px-3 py-2 outline-none" asChild>
                  <Link to="/audit">{t.audit}</Link>
                </Dropdown.Item>
                <Dropdown.Item className="block rounded-lg px-3 py-2 outline-none" asChild>
                  <Link to="/account">{t.account}</Link>
                </Dropdown.Item>
                <Dropdown.Item className="block w-full rounded-lg px-3 py-2 text-left outline-none" onSelect={() => void logout()}>
                  {t.logout}
                </Dropdown.Item>
              </Dropdown.Content>
            </Dropdown.Portal>
          </Dropdown.Root>
        </div>
      </header>
      <main id="main" className="mx-auto max-w-6xl p-4">
        <p className="sr-only" aria-live="polite">
          {stations.data ? `${t.statusChanged}. ${summaryLine(stations.data.items)}` : ""}
        </p>
        <Outlet context={{ live, now: syncedNow() }} />
      </main>
    </div>
  );
}

function mergeStation(page: Page<StationView> | undefined, station: StationView): Page<StationView> {
  if (!page) {
    return { items: [station] };
  }
  const exists = page.items.some((item) => item.id === station.id);
  return {
    ...page,
    items: exists ? page.items.map((item) => (item.id === station.id ? station : item)) : [...page.items, station],
  };
}

export type ShellContext = { live: LiveStatus; now: number };
