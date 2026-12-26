import * as Label from "@radix-ui/react-label";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Link } from "react-router";
import { StateBlock } from "../../components/ui";
import { api } from "../../lib/api";
import { t } from "../../lib/strings";
import { formatDateTime } from "../../lib/time";
import { useMe } from "../auth/session";
import type { PlatformTenant } from "../../lib/types";

export function PlatformPage() {
  const me = useMe();
  const queryClient = useQueryClient();
  const tenants = useQuery({
    queryKey: ["platform-tenants"],
    queryFn: () => api.platformTenants(),
    enabled: me.role === "PLATFORM_ADMIN" && (me.requireTwoFactor !== true || me.totpEnabled === true),
  });
  const [email, setEmail] = useState("");
  const [parlorName, setParlorName] = useState("");
  const [maxStations, setMaxStations] = useState(20);
  const [validUntil, setValidUntil] = useState("");
  const [inviteUrl, setInviteUrl] = useState("");
  const [selected, setSelected] = useState<string | null>(null);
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
      setEmail("");
      setParlorName("");
      await queryClient.invalidateQueries({ queryKey: ["platform-tenants"] });
    },
  });

  if (me.role !== "PLATFORM_ADMIN") {
    return <StateBlock title={t.forbidden} />;
  }
  if (me.requireTwoFactor && me.totpEnabled !== true) {
    return <StateBlock title={t.totpRequiredPlatform} />;
  }
  if (tenants.isPending) {
    return <div className="skeleton-grid" aria-busy="true"><div className="skeleton" /><div className="skeleton" /></div>;
  }
  if (tenants.isError) {
    return <StateBlock title={t.genericError} action={{ label: t.retry, onClick: () => void tenants.refetch() }} />;
  }

  return (
    <div className="space-y-6">
      <h2 className="text-xl">{t.platformTitle}</h2>
      <p className="text-sm"><Link to="/platform/admins">{t.adminsTitle}</Link></p>
      <form className="panel space-y-3 rounded-2xl p-4" onSubmit={(event) => { event.preventDefault(); invite.mutate(); }}>
        <h3>{t.inviteOwner}</h3>
        <div className="field">
          <Label.Root htmlFor="invite-email">{t.email}</Label.Root>
          <input id="invite-email" type="email" value={email} onChange={(event) => setEmail(event.target.value)} />
        </div>
        <div className="field">
          <Label.Root htmlFor="invite-parlor">{t.parlorName}</Label.Root>
          <input id="invite-parlor" value={parlorName} onChange={(event) => setParlorName(event.target.value)} />
        </div>
        <div className="field">
          <Label.Root htmlFor="invite-max">{t.maxStations}</Label.Root>
          <input id="invite-max" inputMode="numeric" value={String(maxStations)} onChange={(event) => setMaxStations(Number(event.target.value))} />
        </div>
        <div className="field">
          <Label.Root htmlFor="invite-until">{t.validUntil}</Label.Root>
          <input id="invite-until" type="datetime-local" value={validUntil} onChange={(event) => setValidUntil(event.target.value)} />
        </div>
        {invite.isError ? <p role="alert">{t.genericError}</p> : null}
        <button className="btn" type="submit" disabled={invite.isPending}>{t.inviteOwner}</button>
        {inviteUrl ? (
          <p className="text-sm" role="status">
            {t.inviteCreated} {t.inviteLink}: <a href={inviteUrl}>{inviteUrl}</a>
          </p>
        ) : null}
      </form>
      {tenants.data.length === 0 ? (
        <StateBlock title={t.platformEmpty} />
      ) : (
        <div className="space-y-3">
          {tenants.data.map((tenant) => (
            <TenantRow key={tenant.id} tenant={tenant} open={selected === tenant.id} onOpen={() => setSelected(selected === tenant.id ? null : tenant.id)} />
          ))}
        </div>
      )}
    </div>
  );
}

function TenantRow({ tenant, open, onOpen }: { tenant: PlatformTenant; open: boolean; onOpen: () => void }) {
  const queryClient = useQueryClient();
  const [maxStations, setMaxStations] = useState(tenant.max_stations);
  const [validUntil, setValidUntil] = useState(tenant.valid_until ? tenant.valid_until.slice(0, 16) : "");
  const [amount, setAmount] = useState("0");
  const [paidOn, setPaidOn] = useState("");
  const [mode, setMode] = useState("");
  const [reference, setReference] = useState("");
  const [periodStart, setPeriodStart] = useState("");
  const [periodEnd, setPeriodEnd] = useState("");
  const stations = useQuery({ queryKey: ["platform-stations", tenant.id], queryFn: () => api.platformStations(tenant.id), enabled: open });
  const payments = useQuery({ queryKey: ["platform-payments", tenant.id], queryFn: () => api.platformPayments(tenant.id), enabled: open });
  const refresh = () => queryClient.invalidateQueries({ queryKey: ["platform-tenants"] });
  const resend = useMutation({ mutationFn: () => api.resendInvite(tenant.id) });
  const suspend = useMutation({ mutationFn: () => api.suspendTenant(tenant.id), onSuccess: refresh });
  const reactivate = useMutation({ mutationFn: () => api.reactivateTenant(tenant.id), onSuccess: refresh });
  const savePlan = useMutation({
    mutationFn: () => api.editPlan(tenant.id, { maxStations, validUntil: validUntil ? new Date(validUntil).toISOString() : undefined }),
    onSuccess: refresh,
  });
  const pay = useMutation({
    mutationFn: () =>
      api.addPayment(tenant.id, {
        amountPaise: Number(amount),
        paidOn,
        mode,
        reference,
        periodStart,
        periodEnd,
      }),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["platform-payments", tenant.id] });
    },
  });

  return (
    <article className="panel rounded-2xl p-4">
      <button className="w-full text-left" type="button" onClick={onOpen}>
        <strong>{tenant.name}</strong>
        <p className="muted text-sm">{tenant.owner_email} · {tenant.status === "SUSPENDED" ? t.suspended : t.active}</p>
        <p className="text-sm">{t.stationsUsed}: {tenant.stations_used}/{tenant.max_stations}</p>
        <p className="text-sm">{t.validUntil}: {tenant.valid_until ? formatDateTime(tenant.valid_until) : "—"}</p>
        <p className="text-sm">{t.lastLogin}: {tenant.last_login_at ? formatDateTime(tenant.last_login_at) : "—"}</p>
      </button>
      {open ? (
        <div className="mt-4 space-y-3">
          <div className="flex flex-wrap gap-2">
            <button className="btn secondary" type="button" onClick={() => resend.mutate()}>{t.resendInvite}</button>
            {tenant.status === "SUSPENDED" ? (
              <button className="btn secondary" type="button" onClick={() => reactivate.mutate()}>{t.reactivate}</button>
            ) : (
              <button className="btn secondary" type="button" onClick={() => suspend.mutate()}>{t.suspend}</button>
            )}
          </div>
          {resend.data ? <p className="text-sm">{t.inviteLink}: <a href={resend.data.invite_url}>{resend.data.invite_url}</a></p> : null}
          <div className="field">
            <Label.Root htmlFor={`max-${tenant.id}`}>{t.maxStations}</Label.Root>
            <input id={`max-${tenant.id}`} inputMode="numeric" value={String(maxStations)} onChange={(event) => setMaxStations(Number(event.target.value))} />
          </div>
          <div className="field">
            <Label.Root htmlFor={`until-${tenant.id}`}>{t.validUntil}</Label.Root>
            <input id={`until-${tenant.id}`} type="datetime-local" value={validUntil} onChange={(event) => setValidUntil(event.target.value)} />
          </div>
          <button className="btn" type="button" onClick={() => savePlan.mutate()}>{t.savePlan}</button>
          <h3>{t.tenantStations}</h3>
          {stations.data?.length ? (
            <ul>{stations.data.map((station) => <li key={station.id}>{station.name}</li>)}</ul>
          ) : (
            <p className="muted text-sm">{t.noStations}</p>
          )}
          <h3>{t.payments}</h3>
          {payments.data?.map((row) => (
            <p key={row.id} className="text-sm">{row.paid_on} · {row.amount_paise} · {row.mode} · {row.reference}</p>
          ))}
          <form className="space-y-2" onSubmit={(event) => { event.preventDefault(); pay.mutate(); }}>
            <div className="field"><Label.Root htmlFor={`amt-${tenant.id}`}>{t.amount}</Label.Root><input id={`amt-${tenant.id}`} value={amount} onChange={(event) => setAmount(event.target.value)} /></div>
            <div className="field"><Label.Root htmlFor={`paid-${tenant.id}`}>{t.paidOn}</Label.Root><input id={`paid-${tenant.id}`} type="date" value={paidOn} onChange={(event) => setPaidOn(event.target.value)} /></div>
            <div className="field"><Label.Root htmlFor={`mode-${tenant.id}`}>{t.paymentMode}</Label.Root><input id={`mode-${tenant.id}`} value={mode} onChange={(event) => setMode(event.target.value)} /></div>
            <div className="field"><Label.Root htmlFor={`ref-${tenant.id}`}>{t.paymentReference}</Label.Root><input id={`ref-${tenant.id}`} value={reference} onChange={(event) => setReference(event.target.value)} /></div>
            <div className="field"><Label.Root htmlFor={`ps-${tenant.id}`}>{t.periodStart}</Label.Root><input id={`ps-${tenant.id}`} type="date" value={periodStart} onChange={(event) => setPeriodStart(event.target.value)} /></div>
            <div className="field"><Label.Root htmlFor={`pe-${tenant.id}`}>{t.periodEnd}</Label.Root><input id={`pe-${tenant.id}`} type="date" value={periodEnd} onChange={(event) => setPeriodEnd(event.target.value)} /></div>
            <button className="btn" type="submit">{t.addPayment}</button>
          </form>
        </div>
      ) : null}
    </article>
  );
}
