import * as Label from "@radix-ui/react-label";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useNavigate } from "react-router";
import { api } from "../../lib/api";
import { t } from "../../lib/strings";
import { setAccessToken } from "../../lib/token";
import { useMe } from "../auth/session";

export function AccountPage() {
  const me = useMe();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const settings = useQuery({ queryKey: ["settings"], queryFn: () => api.settings(), enabled: me.role === "OWNER" });
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [grace, setGrace] = useState<number | null>(null);
  const [warning, setWarning] = useState<boolean | null>(null);
  const [notice, setNotice] = useState("");
  const password = useMutation({
    mutationFn: () => api.password(currentPassword, newPassword),
    onSuccess: async () => {
      setNotice(t.passwordChanged);
      setAccessToken(null);
      queryClient.clear();
      void navigate("/login");
    },
  });
  const saveSettings = useMutation({
    mutationFn: () =>
      api.patchSettings({
        final_warning_enabled: warning ?? settings.data?.final_warning_enabled,
        default_grace_minutes: grace ?? settings.data?.default_grace_minutes,
      }),
    onSuccess: async () => {
      setNotice(t.settingsSaved);
      await queryClient.invalidateQueries({ queryKey: ["settings"] });
    },
  });

  return (
    <div className="mx-auto max-w-lg space-y-8">
      <h2 className="text-xl">{t.accountTitle}</h2>
      <p className="muted text-sm">{me.email}</p>
      <form className="space-y-3" onSubmit={(event) => { event.preventDefault(); password.mutate(); }}>
        <div className="field">
          <Label.Root htmlFor="current-password">{t.currentPassword}</Label.Root>
          <input id="current-password" type="password" autoComplete="current-password" value={currentPassword} onChange={(event) => setCurrentPassword(event.target.value)} />
        </div>
        <div className="field">
          <Label.Root htmlFor="new-password">{t.newPassword}</Label.Root>
          <input id="new-password" type="password" autoComplete="new-password" value={newPassword} onChange={(event) => setNewPassword(event.target.value)} />
        </div>
        <p className="muted text-sm">{t.passwordPolicy}</p>
        {password.isError ? <p role="alert">{t.genericError}</p> : null}
        <button className="btn" type="submit" disabled={password.isPending || newPassword.length < 12}>{t.changePassword}</button>
      </form>
      <section className="panel rounded-2xl p-4">
        <h3>{t.twoFactorTitle}</h3>
        <p className="muted mt-2 text-sm">{t.twoFactorUnavailable}</p>
      </section>
      {me.role === "OWNER" ? (
        <form className="space-y-3" onSubmit={(event) => { event.preventDefault(); saveSettings.mutate(); }}>
          <h3>{t.settingsTitle}</h3>
          {settings.isPending ? <p>{t.loading}</p> : null}
          {settings.isError ? <p role="alert">{t.genericError}</p> : null}
          {settings.data ? (
            <>
              <label className="flex min-h-11 items-center gap-3 text-sm">
                <input
                  type="checkbox"
                  checked={warning ?? settings.data.final_warning_enabled}
                  onChange={(event) => setWarning(event.target.checked)}
                />
                {t.finalWarning}
              </label>
              <div className="field">
                <Label.Root htmlFor="grace">{t.defaultGrace}</Label.Root>
                <input id="grace" inputMode="numeric" value={String(grace ?? settings.data.default_grace_minutes)} onChange={(event) => setGrace(Number(event.target.value))} />
              </div>
            </>
          ) : null}
          {notice ? <p role="status">{notice}</p> : null}
          <button className="btn" type="submit" disabled={saveSettings.isPending || !settings.data}>{t.save}</button>
        </form>
      ) : null}
    </div>
  );
}
