import * as Label from "@radix-ui/react-label";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useMemo, useState } from "react";
import { Link } from "react-router";
import { ConfirmDialog } from "../../components/ConfirmDialog";
import { StateBlock } from "../../components/ui";
import { ApiError, api } from "../../lib/api";
import { generatePassword } from "../../lib/generatePassword";
import { passwordRuleState } from "../../lib/passwordRules";
import { t } from "../../lib/strings";
import { formatDateTime } from "../../lib/time";
import type { PlatformAdmin } from "../../lib/types";
import { useMe } from "../auth/session";

export function AdminsPage() {
  const me = useMe();
  const queryClient = useQueryClient();
  const [search, setSearch] = useState("");
  const admins = useQuery({
    queryKey: ["platform-admins", search],
    queryFn: () => api.platformAdmins(search),
    enabled: me.role === "PLATFORM_ADMIN",
  });
  const [toast, setToast] = useState("");
  const [toastError, setToastError] = useState("");
  const [mode, setMode] = useState<"create" | "invite">("create");
  const [email, setEmail] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [parlorName, setParlorName] = useState("");
  const [phone, setPhone] = useState("");
  const [maxStations, setMaxStations] = useState(20);
  const [validUntil, setValidUntil] = useState("");
  const [password, setPassword] = useState("");
  const [shownOnce, setShownOnce] = useState("");
  const [mustChange, setMustChange] = useState(true);
  const [inviteUrl, setInviteUrl] = useState("");
  const [editing, setEditing] = useState<PlatformAdmin | null>(null);
  const rules = passwordRuleState(password);

  const refresh = async (message: string) => {
    setToastError("");
    setToast(message);
    await queryClient.invalidateQueries({ queryKey: ["platform-admins"] });
  };

  const create = useMutation({
    mutationFn: () =>
      api.createAdmin({
        email,
        displayName,
        parlorName,
        phone,
        maxStations,
        validUntil: new Date(validUntil).toISOString(),
        password,
        mustChangePassword: mustChange,
      }),
    onSuccess: async () => {
      setShownOnce(password);
      setEmail("");
      setDisplayName("");
      setParlorName("");
      setPhone("");
      setPassword("");
      await refresh(t.adminCreated);
    },
    onError: (error) => setToastError(error instanceof ApiError && error.code === "EMAIL_TAKEN" ? t.genericError : t.genericError),
  });
  const invite = useMutation({
    mutationFn: () =>
      api.inviteOwner({
        email,
        parlorName,
        maxStations,
        validUntil: new Date(validUntil).toISOString(),
      }),
    onSuccess: async (body) => {
      setInviteUrl(body.invite_url);
      await refresh(t.inviteCreated);
    },
    onError: () => setToastError(t.genericError),
  });

  const visible = useMemo(() => admins.data ?? [], [admins.data]);

  if (me.role !== "PLATFORM_ADMIN") {
    return <StateBlock title={t.forbidden} />;
  }
  if (me.requireTwoFactor && me.totpEnabled !== true) {
    return <StateBlock title={t.totpRequiredPlatform} />;
  }
  if (admins.isPending) {
    return <div className="skeleton-grid" aria-busy="true"><div className="skeleton" /><div className="skeleton" /></div>;
  }
  if (admins.isError) {
    const totp = admins.error instanceof ApiError && admins.error.code === "TOTP_REQUIRED";
    return <StateBlock title={totp ? t.totpRequiredPlatform : t.genericError} action={{ label: t.retry, onClick: () => void admins.refetch() }} />;
  }

  return (
    <div className="space-y-6">
      <p className="text-sm"><Link to="/platform">{t.platformTitle}</Link></p>
      <h2 className="text-xl">{t.adminsTitle}</h2>
      {toast ? <p className="toast" role="status">{toast}</p> : null}
      {toastError ? <p role="alert">{toastError}</p> : null}
      <div className="flex flex-wrap gap-2">
        <button className={mode === "create" ? "btn" : "btn secondary"} type="button" onClick={() => setMode("create")}>{t.createAdmin}</button>
        <button className={mode === "invite" ? "btn" : "btn secondary"} type="button" onClick={() => setMode("invite")}>{t.inviteByEmail}</button>
      </div>
      <form
        className="panel glass-card space-y-3 rounded-2xl p-4"
        onSubmit={(event) => {
          event.preventDefault();
          if (mode === "create") {
            create.mutate();
          } else {
            invite.mutate();
          }
        }}
      >
        <div className="field">
          <Label.Root htmlFor="admin-email">{t.email}</Label.Root>
          <input id="admin-email" type="email" value={email} onChange={(event) => setEmail(event.target.value)} />
        </div>
        {mode === "create" ? (
          <div className="field">
            <Label.Root htmlFor="admin-name">{t.displayName}</Label.Root>
            <input id="admin-name" value={displayName} onChange={(event) => setDisplayName(event.target.value)} />
          </div>
        ) : null}
        <div className="field">
          <Label.Root htmlFor="admin-parlor">{t.parlorName}</Label.Root>
          <input id="admin-parlor" value={parlorName} onChange={(event) => setParlorName(event.target.value)} />
        </div>
        {mode === "create" ? (
          <div className="field">
            <Label.Root htmlFor="admin-phone">{t.phone}</Label.Root>
            <input id="admin-phone" value={phone} onChange={(event) => setPhone(event.target.value)} />
          </div>
        ) : null}
        <div className="field">
          <Label.Root htmlFor="admin-max">{t.maxStations}</Label.Root>
          <input id="admin-max" inputMode="numeric" value={String(maxStations)} onChange={(event) => setMaxStations(Number(event.target.value))} />
        </div>
        <div className="field">
          <Label.Root htmlFor="admin-until">{t.validUntil}</Label.Root>
          <input id="admin-until" type="datetime-local" value={validUntil} onChange={(event) => setValidUntil(event.target.value)} />
        </div>
        {mode === "create" ? (
          <>
            <div className="field">
              <Label.Root htmlFor="admin-password">{t.initialPassword}</Label.Root>
              <input id="admin-password" type="text" autoComplete="new-password" value={password} onChange={(event) => setPassword(event.target.value)} />
            </div>
            <p className="muted text-sm">{rules.lengthOk ? t.passwordRuleLength : t.passwordPolicy}</p>
            <div className="flex flex-wrap gap-2">
              <button
                className="btn secondary"
                type="button"
                onClick={() => {
                  const next = generatePassword();
                  setPassword(next);
                  setShownOnce(next);
                }}
              >
                {t.generatePassword}
              </button>
              {shownOnce ? (
                <button
                  className="btn secondary"
                  type="button"
                  onClick={() => {
                    void navigator.clipboard.writeText(shownOnce);
                    setToast(t.copied);
                  }}
                >
                  {t.copyPassword}
                </button>
              ) : null}
            </div>
            {shownOnce ? <p className="text-sm" role="status">{shownOnce}</p> : null}
            <label className="flex min-h-11 items-center gap-3 text-sm">
              <input type="checkbox" checked={mustChange} onChange={(event) => setMustChange(event.target.checked)} />
              {t.mustChangePassword}
            </label>
          </>
        ) : null}
        <button
          className="btn shimmer"
          type="submit"
          disabled={create.isPending || invite.isPending || email.trim().length < 3 || parlorName.trim().length < 1 || validUntil.length < 8 || (mode === "create" && !rules.lengthOk)}
        >
          {mode === "create" ? t.createAdmin : t.inviteOwner}
        </button>
        {inviteUrl ? (
          <p className="text-sm" role="status">
            {t.inviteLink}: <a href={inviteUrl}>{inviteUrl}</a>
          </p>
        ) : null}
      </form>
      <label className="field max-w-sm">
        <span>{t.searchAdmins}</span>
        <input value={search} onChange={(event) => setSearch(event.target.value)} />
      </label>
      {visible.length === 0 ? (
        <StateBlock title={t.adminsEmpty} />
      ) : (
        <div className="space-y-3">
          {visible.map((admin) => (
            <AdminRow
              key={admin.tenant_id}
              admin={admin}
              open={editing?.tenant_id === admin.tenant_id}
              onOpen={() => setEditing(editing?.tenant_id === admin.tenant_id ? null : admin)}
              onDone={refresh}
              onError={() => setToastError(t.genericError)}
            />
          ))}
        </div>
      )}
    </div>
  );
}

function statusLabel(admin: PlatformAdmin): string {
  if (admin.tenant_status === "ARCHIVED") return t.archived;
  if (admin.user_status === "DISABLED") return t.disabled;
  if (admin.user_status === "INVITED") return t.invited;
  if (admin.tenant_status === "SUSPENDED") return t.suspended;
  return t.active;
}

function AdminRow({
  admin,
  open,
  onOpen,
  onDone,
  onError,
}: {
  admin: PlatformAdmin;
  open: boolean;
  onOpen: () => void;
  onDone: (message: string) => Promise<void>;
  onError: () => void;
}) {
  const [email, setEmail] = useState(admin.email);
  const [displayName, setDisplayName] = useState(admin.display_name ?? "");
  const [phone, setPhone] = useState(admin.phone ?? "");
  const [parlorName, setParlorName] = useState(admin.parlor_name);
  const [maxStations, setMaxStations] = useState(admin.max_stations);
  const [validUntil, setValidUntil] = useState(admin.valid_until ? admin.valid_until.slice(0, 16) : "");
  const [password, setPassword] = useState("");
  const [shownOnce, setShownOnce] = useState("");
  const [disableOpen, setDisableOpen] = useState(false);
  const [archiveOpen, setArchiveOpen] = useState(false);
  const rules = passwordRuleState(password);
  const save = useMutation({
    mutationFn: () =>
      api.editAdmin(admin.tenant_id, {
        email,
        displayName,
        phone,
        parlorName,
        maxStations,
        validUntil: validUntil ? new Date(validUntil).toISOString() : undefined,
      }),
    onSuccess: () => onDone(t.adminSaved),
    onError,
  });
  const reset = useMutation({
    mutationFn: () => api.resetAdminPassword(admin.tenant_id, password, true),
    onSuccess: () => onDone(t.passwordResetDone),
    onError,
  });
  const disable = useMutation({
    mutationFn: () => api.disableAdmin(admin.tenant_id),
    onSuccess: async () => {
      setDisableOpen(false);
      await onDone(t.adminDisabled);
    },
    onError,
  });
  const enable = useMutation({
    mutationFn: () => api.enableAdmin(admin.tenant_id),
    onSuccess: () => onDone(t.adminEnabled),
    onError,
  });
  const resend = useMutation({
    mutationFn: () => api.resendAdminInvite(admin.tenant_id),
    onSuccess: () => onDone(t.inviteResent),
    onError,
  });
  const archive = useMutation({
    mutationFn: () => api.archiveAdmin(admin.tenant_id),
    onSuccess: async () => {
      setArchiveOpen(false);
      await onDone(t.adminArchived);
    },
    onError,
  });

  return (
    <article className="panel glass-card rounded-2xl p-4">
      <button className="w-full text-left" type="button" onClick={onOpen}>
        <strong>{admin.parlor_name}</strong>
        <p className="muted text-sm">{admin.email} · {admin.display_name || "—"}</p>
        <p className="text-sm"><span className="chip">{statusLabel(admin)}</span></p>
        <p className="text-sm">{t.stationsUsed}: {admin.stations_used}/{admin.max_stations}</p>
        <p className="text-sm">{t.validUntil}: {admin.valid_until ? formatDateTime(admin.valid_until) : "—"}</p>
        <p className="text-sm">{t.lastLogin}: {admin.last_login_at ? formatDateTime(admin.last_login_at) : "—"}</p>
      </button>
      {open ? (
        <form className="mt-4 space-y-3" onSubmit={(event) => { event.preventDefault(); save.mutate(); }}>
          <div className="field"><Label.Root htmlFor={`edit-email-${admin.tenant_id}`}>{t.email}</Label.Root><input id={`edit-email-${admin.tenant_id}`} value={email} onChange={(event) => setEmail(event.target.value)} /></div>
          <div className="field"><Label.Root htmlFor={`edit-name-${admin.tenant_id}`}>{t.displayName}</Label.Root><input id={`edit-name-${admin.tenant_id}`} value={displayName} onChange={(event) => setDisplayName(event.target.value)} /></div>
          <div className="field"><Label.Root htmlFor={`edit-phone-${admin.tenant_id}`}>{t.phone}</Label.Root><input id={`edit-phone-${admin.tenant_id}`} value={phone} onChange={(event) => setPhone(event.target.value)} /></div>
          <div className="field"><Label.Root htmlFor={`edit-parlor-${admin.tenant_id}`}>{t.parlorName}</Label.Root><input id={`edit-parlor-${admin.tenant_id}`} value={parlorName} onChange={(event) => setParlorName(event.target.value)} /></div>
          <div className="field"><Label.Root htmlFor={`edit-max-${admin.tenant_id}`}>{t.maxStations}</Label.Root><input id={`edit-max-${admin.tenant_id}`} inputMode="numeric" value={String(maxStations)} onChange={(event) => setMaxStations(Number(event.target.value))} /></div>
          <div className="field"><Label.Root htmlFor={`edit-until-${admin.tenant_id}`}>{t.validUntil}</Label.Root><input id={`edit-until-${admin.tenant_id}`} type="datetime-local" value={validUntil} onChange={(event) => setValidUntil(event.target.value)} /></div>
          <button className="btn" type="submit" disabled={save.isPending}>{t.saveAdmin}</button>
          <div className="field">
            <Label.Root htmlFor={`reset-${admin.tenant_id}`}>{t.staffPassword}</Label.Root>
            <input id={`reset-${admin.tenant_id}`} value={password} onChange={(event) => setPassword(event.target.value)} />
          </div>
          <p className="muted text-sm">{rules.filled ? (rules.lengthOk ? t.passwordRuleLength : t.passwordTooShort) : t.passwordPolicy}</p>
          <div className="flex flex-wrap gap-2">
            <button className="btn secondary" type="button" onClick={() => { const next = generatePassword(); setPassword(next); setShownOnce(next); }}>{t.generatePassword}</button>
            {shownOnce ? <button className="btn secondary" type="button" onClick={() => { void navigator.clipboard.writeText(shownOnce); }}>{t.copyPassword}</button> : null}
            <button className="btn secondary" type="button" disabled={!rules.lengthOk || reset.isPending} onClick={() => reset.mutate()}>{t.resetPassword}</button>
          </div>
          {shownOnce ? <p className="text-sm">{shownOnce}</p> : null}
          <div className="flex flex-wrap gap-2">
            {admin.user_status === "INVITED" ? (
              <button className="btn secondary" type="button" onClick={() => resend.mutate()}>{t.resendInvite}</button>
            ) : null}
            {admin.user_status === "DISABLED" ? (
              <button className="btn secondary" type="button" onClick={() => enable.mutate()}>{t.enableAdmin}</button>
            ) : (
              <button className="btn secondary" type="button" onClick={() => setDisableOpen(true)}>{t.disableAdmin}</button>
            )}
            {admin.tenant_status !== "ARCHIVED" ? (
              <button className="btn secondary" type="button" onClick={() => setArchiveOpen(true)}>{t.archiveAdmin}</button>
            ) : null}
          </div>
        </form>
      ) : null}
      <ConfirmDialog
        open={disableOpen}
        title={t.disableTitle}
        body={t.disableBody}
        confirmLabel={t.disableAdmin}
        onOpenChange={setDisableOpen}
        confirmDisabled={disable.isPending}
        onConfirm={() => disable.mutate()}
      />
      <ConfirmDialog
        open={archiveOpen}
        title={t.archiveTitle}
        body={t.archiveBody}
        confirmLabel={t.archiveAdmin}
        onOpenChange={setArchiveOpen}
        confirmDisabled={archive.isPending}
        onConfirm={() => archive.mutate()}
      />
    </article>
  );
}
