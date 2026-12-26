import * as Label from "@radix-ui/react-label";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Link, useNavigate } from "react-router";
import { ApiError, api } from "../../lib/api";
import { passwordRuleState } from "../../lib/passwordRules";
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
  const [displayName, setDisplayName] = useState(me.displayName ?? "");
  const [phone, setPhone] = useState(me.phone ?? "");
  const [parlorName, setParlorName] = useState(me.tenantName);
  const password = useMutation({
    mutationFn: () => api.password(currentPassword, newPassword),
    onSuccess: async () => {
      setNotice(t.passwordChanged);
      setAccessToken(null);
      queryClient.clear();
      void navigate("/login");
    },
  });
  const newPasswordRules = passwordRuleState(newPassword);
  const saveProfile = useMutation({
    mutationFn: () => api.profile({ displayName, phone, parlorName }),
    onSuccess: async () => {
      setNotice(t.profileSaved);
      await queryClient.invalidateQueries({ queryKey: ["me"] });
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
      <p className="text-sm"><Link to={me.role === "PLATFORM_ADMIN" ? "/platform" : "/"}>{me.role === "PLATFORM_ADMIN" ? t.platform : t.backHome}</Link></p>
      <h2 className="text-xl">{t.accountTitle}</h2>
      <p className="muted text-sm">{me.email}</p>
      {me.role === "OWNER" || me.role === "PLATFORM_ADMIN" ? (
        <form className="space-y-3" onSubmit={(event) => { event.preventDefault(); saveProfile.mutate(); }}>
          <div className="field">
            <Label.Root htmlFor="display-name">{t.displayName}</Label.Root>
            <input id="display-name" value={displayName} onChange={(event) => setDisplayName(event.target.value)} />
          </div>
          <div className="field">
            <Label.Root htmlFor="phone">{t.phone}</Label.Root>
            <input id="phone" value={phone} onChange={(event) => setPhone(event.target.value)} />
          </div>
          {me.role === "OWNER" ? (
            <div className="field">
              <Label.Root htmlFor="parlor-name">{t.parlorName}</Label.Root>
              <input id="parlor-name" value={parlorName} onChange={(event) => setParlorName(event.target.value)} />
            </div>
          ) : null}
          {me.role === "OWNER" ? (
            <section className="panel rounded-2xl p-4">
              <h3>{t.planReadOnly}</h3>
              <p className="text-sm">{t.tenantStatus}: {me.tenantStatus}</p>
              <p className="text-sm">{t.maxStations}: {me.stationsUsed ?? 0}/{me.maxStations ?? "—"}</p>
              <p className="text-sm">{t.validUntil}: {me.validUntil ?? "—"}</p>
            </section>
          ) : null}
          <button className="btn" type="submit" disabled={saveProfile.isPending}>{t.save}</button>
        </form>
      ) : null}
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
        {newPasswordRules.filled ? (
          <p className="text-sm" role="status">{newPasswordRules.lengthOk ? t.passwordRuleLength : t.passwordTooShort}</p>
        ) : null}
        {password.isError ? (
          <p role="alert">
            {password.error instanceof ApiError && password.error.fieldErrors.newPassword
              ? password.error.fieldErrors.newPassword
              : password.error instanceof ApiError && password.error.code === "VALIDATION"
                ? t.passwordPolicy
                : t.genericError}
          </p>
        ) : null}
        <button className="btn" type="submit" disabled={password.isPending || !newPasswordRules.lengthOk}>{t.changePassword}</button>
      </form>
      <section className="panel rounded-2xl p-4">
        <h3>{t.twoFactorTitle}</h3>
        {me.role === "OWNER" || me.role === "PLATFORM_ADMIN" ? <TwoFactor allowDisable={me.role === "OWNER"} /> : <p className="muted mt-2 text-sm">{t.twoFactorStaff}</p>}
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

function TwoFactor({ allowDisable }: { allowDisable: boolean }) {
  const queryClient = useQueryClient();
  const [secret, setSecret] = useState("");
  const [uri, setUri] = useState("");
  const [code, setCode] = useState("");
  const [password, setPassword] = useState("");
  const [recovery, setRecovery] = useState<string[]>([]);
  const [error, setError] = useState("");
  const setup = useMutation({
    mutationFn: () => api.setupTotp(),
    onSuccess: (body) => {
      setSecret(body.secret);
      setUri(body.otpauth_uri);
      setError("");
    },
    onError: () => setError(t.genericError),
  });
  const enable = useMutation({
    mutationFn: () => api.enableTotp(code),
    onSuccess: (body) => {
      setRecovery(body.recovery_codes);
      setSecret("");
      setError("");
      void queryClient.invalidateQueries({ queryKey: ["me"] });
    },
    onError: () => setError(t.genericError),
  });
  const disable = useMutation({
    mutationFn: () => api.disableTotp(password, code),
    onSuccess: () => {
      setRecovery([]);
      setError("");
    },
    onError: () => setError(t.genericError),
  });
  return (
    <div className="mt-3 space-y-3">
      <button className="btn" type="button" onClick={() => setup.mutate()} disabled={setup.isPending}>{t.twoFactorStart}</button>
      {secret ? <p className="text-sm">{t.twoFactorSecret}<br />{secret}<br />{uri}</p> : null}
      <div className="field">
        <Label.Root htmlFor="totp-code">{t.twoFactorCode}</Label.Root>
        <input id="totp-code" inputMode="numeric" value={code} onChange={(event) => setCode(event.target.value)} />
      </div>
      <button className="btn" type="button" onClick={() => enable.mutate()} disabled={code.length < 6 || enable.isPending}>{t.twoFactorEnable}</button>
      {recovery.length > 0 ? (
        <div>
          <p>{t.twoFactorRecovery}</p>
          <ul>{recovery.map((item) => <li key={item}>{item}</li>)}</ul>
        </div>
      ) : null}
      {allowDisable ? (
        <>
          <div className="field">
            <Label.Root htmlFor="totp-password">{t.currentPassword}</Label.Root>
            <input id="totp-password" type="password" value={password} onChange={(event) => setPassword(event.target.value)} />
          </div>
          <button className="btn" type="button" onClick={() => disable.mutate()} disabled={disable.isPending || password.length < 12 || code.length < 6}>{t.twoFactorDisable}</button>
        </>
      ) : null}
      {error ? <p role="alert">{error}</p> : null}
    </div>
  );
}
