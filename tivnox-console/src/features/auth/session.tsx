import { createContext, useContext, useEffect, useState } from "react";
import type { ReactNode } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Navigate } from "react-router";
import { api, refresh } from "../../lib/api";
import { t } from "../../lib/strings";
import { setAccessToken } from "../../lib/token";
import type { Me } from "../../lib/types";

const AuthContext = createContext<Me | null>(null);

export function useMe(): Me {
  const me = useContext(AuthContext);
  if (!me) {
    throw new Error("missing auth");
  }
  return me;
}

const IDLE_MS = 8 * 60 * 60 * 1000;

export function RequireAuth({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const boot = useQuery({
    queryKey: ["me"],
    queryFn: async () => {
      await refresh();
      return api.me();
    },
    retry: false,
    staleTime: 60_000,
  });

  useEffect(() => {
    let timer = window.setTimeout(() => {
      void api.logout().finally(() => {
        setAccessToken(null);
        queryClient.clear();
        window.location.assign("/login?idle=1");
      });
    }, IDLE_MS);
    const bump = () => {
      window.clearTimeout(timer);
      timer = window.setTimeout(() => {
        void api.logout().finally(() => {
          setAccessToken(null);
          queryClient.clear();
          window.location.assign("/login?idle=1");
        });
      }, IDLE_MS);
    };
    window.addEventListener("pointerdown", bump);
    window.addEventListener("keydown", bump);
    return () => {
      window.clearTimeout(timer);
      window.removeEventListener("pointerdown", bump);
      window.removeEventListener("keydown", bump);
    };
  }, [queryClient]);

  if (boot.isPending) {
    return <p className="p-8" role="status">{t.loading}</p>;
  }
  if (boot.isError || !boot.data) {
    return <Navigate to="/login" replace />;
  }
  if (boot.data.role === "PLATFORM_ADMIN" && boot.data.totpEnabled !== true && window.location.pathname !== "/account") {
    return <Navigate to="/account" replace />;
  }
  return <AuthContext.Provider value={boot.data}>{children}</AuthContext.Provider>;
}

export function useTheme() {
  const [override, setOverride] = useState<"dark" | "light" | null>(null);
  const [systemLight, setSystemLight] = useState(() => window.matchMedia("(prefers-color-scheme: light)").matches);
  useEffect(() => {
    const media = window.matchMedia("(prefers-color-scheme: light)");
    const apply = () => setSystemLight(media.matches);
    media.addEventListener("change", apply);
    return () => media.removeEventListener("change", apply);
  }, []);
  const theme = override ?? (systemLight ? "light" : "dark");
  useEffect(() => {
    document.documentElement.dataset.theme = theme;
  }, [theme]);
  return {
    theme,
    toggle() {
      setOverride(theme === "dark" ? "light" : "dark");
    },
  };
}
