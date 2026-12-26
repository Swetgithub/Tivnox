import * as Dropdown from "@radix-ui/react-dropdown-menu";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Link, NavLink, Outlet, useLocation, useNavigate } from "react-router";
import { Banner } from "../components/ui";
import { api } from "../lib/api";
import { t } from "../lib/strings";
import { setAccessToken } from "../lib/token";
import { formatDateTime, syncedNow } from "../lib/time";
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
  const parlor = me.role !== "PLATFORM_ADMIN";
  const stations = useQuery({
    queryKey: ["stations"],
    queryFn: () => api.stations(),
    enabled: parlor,
  });

  useEffect(() => {
    if (me.role === "PLATFORM_ADMIN" && (location.pathname === "/" || location.pathname === "/staff" || location.pathname === "/audit")) {
      void navigate("/platform", { replace: true });
    }
    if (me.role !== "PLATFORM_ADMIN" && location.pathname.startsWith("/platform")) {
      void navigate("/", { replace: true });
    }
  }, [location.pathname, me.role, navigate]);

  useEffect(() => {
    if (!parlor) {
      return;
    }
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
  }, [parlor, queryClient]);

  async function logout() {
    await api.logout();
    setAccessToken(null);
    queryClient.clear();
    void navigate("/login");
  }

  const reminder = planReminder(me.validUntil ?? null, me.serverTime);

  return (
    <div className="app-frame">
      <a className="skip" href="#main">
        {t.product}
      </a>
      {(me.timeScale ?? 1) !== 1 ? (
        <div className="banner test-mode px-4 py-3 text-sm" role="alert">
          {t.testModeBanner.replace("{n}", String(me.secondsPerOwnerMinute ?? 60 / me.timeScale))}
        </div>
      ) : null}
      {reminder ? <Banner>{reminder}</Banner> : null}
      {parlor && live !== "live" ? <Banner>{t.reconnecting}</Banner> : null}
      <header className="app-header sticky-bar">
        <div className="brand-block">
          <Link className="logo-link" to={me.role === "PLATFORM_ADMIN" ? "/platform" : "/"}>
            {t.product}
          </Link>
          <p className="parlor-name">{me.role === "PLATFORM_ADMIN" ? t.platform : me.tenantName}</p>
        </div>
        <div className="header-actions">
          <button className="btn secondary" type="button" onClick={theme.toggle}>
            {theme.theme === "dark" ? t.themeToLight : t.themeToDark}
          </button>
          <Dropdown.Root>
            <Dropdown.Trigger className="btn secondary" type="button">
              {me.displayName || me.email}
            </Dropdown.Trigger>
            <Dropdown.Portal>
              <Dropdown.Content className="panel z-20 min-w-44 rounded-xl p-1" sideOffset={8}>
                {me.role === "OWNER" ? (
                  <Dropdown.Item className="block rounded-lg px-3 py-2 outline-none" asChild>
                    <Link to="/staff">{t.staff}</Link>
                  </Dropdown.Item>
                ) : null}
                {me.role === "OWNER" ? (
                  <Dropdown.Item className="block rounded-lg px-3 py-2 outline-none" asChild>
                    <Link to="/audit">{t.audit}</Link>
                  </Dropdown.Item>
                ) : null}
                {me.role === "PLATFORM_ADMIN" ? (
                  <Dropdown.Item className="block rounded-lg px-3 py-2 outline-none" asChild>
                    <Link to="/platform">{t.platform}</Link>
                  </Dropdown.Item>
                ) : null}
                {me.role === "PLATFORM_ADMIN" ? (
                  <Dropdown.Item className="block rounded-lg px-3 py-2 outline-none" asChild>
                    <Link to="/platform/admins">{t.adminsTitle}</Link>
                  </Dropdown.Item>
                ) : null}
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
      <main id="main" className="app-main">
        <p className="sr-only" aria-live="polite">
          {stations.data ? `${t.statusChanged}.` : ""}
        </p>
        <Outlet context={{ live, now: syncedNow() }} />
      </main>
      <nav className="bottom-nav" aria-label={t.product}>
        {me.role === "PLATFORM_ADMIN" ? (
          <>
            <NavLink to="/platform">{t.platform}</NavLink>
            <NavLink to="/platform/admins">{t.adminsTitle}</NavLink>
          </>
        ) : (
          <NavLink to="/">{t.navStations}</NavLink>
        )}
        {me.role === "OWNER" ? <NavLink to="/staff">{t.staff}</NavLink> : null}
        {me.role === "OWNER" ? <NavLink to="/audit">{t.audit}</NavLink> : null}
        <NavLink to="/account">{t.account}</NavLink>
      </nav>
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

function planReminder(validUntil: string | null, serverTime: string): string | null {
  if (!validUntil) {
    return null;
  }
  const until = Date.parse(validUntil);
  const now = Date.parse(serverTime);
  if (!Number.isFinite(until) || !Number.isFinite(now)) {
    return null;
  }
  if (now >= until) {
    return t.planExpiredBanner;
  }
  if (now >= until - 2 * 24 * 60 * 60 * 1000) {
    return t.planBanner.replace("{date}", formatDateTime(validUntil));
  }
  return null;
}

export type ShellContext = { live: LiveStatus; now: number };
