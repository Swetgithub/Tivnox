import * as Label from "@radix-ui/react-label";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Link } from "react-router";
import { StateBlock } from "../../components/ui";
import { ApiError, api } from "../../lib/api";
import { passwordRuleState } from "../../lib/passwordRules";
import { t } from "../../lib/strings";
import { useMe } from "../auth/session";

export function StaffPage() {
  const me = useMe();
  const queryClient = useQueryClient();
  const staff = useQuery({ queryKey: ["staff"], queryFn: () => api.staff(), enabled: me.role === "OWNER" });
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [reset, setReset] = useState("");
  const [notice, setNotice] = useState("");
  const create = useMutation({
    mutationFn: () => api.createStaff(email, password),
    onSuccess: async () => {
      setNotice(t.staffCreated);
      setEmail("");
      setPassword("");
      await queryClient.invalidateQueries({ queryKey: ["staff"] });
    },
  });
  const patch = useMutation({
    mutationFn: (body: { id: string; status?: string; password?: string }) => api.patchStaff(body.id, body),
    onSuccess: async () => {
      setReset("");
      await queryClient.invalidateQueries({ queryKey: ["staff"] });
    },
  });

  if (me.role !== "OWNER") {
    return <StateBlock title={t.ownerOnly} />;
  }
  if (staff.isPending) {
    return <StateBlock title={t.loading} />;
  }
  if (staff.isError) {
    return <StateBlock title={t.genericError} action={{ label: t.retry, onClick: () => void staff.refetch() }} />;
  }
  return (
    <div className="space-y-6">
      <p className="text-sm"><Link to="/">{t.backHome}</Link></p>
      <h2 className="text-xl">{t.staffTitle}</h2>
      <form className="panel space-y-3 rounded-2xl p-4" onSubmit={(event) => { event.preventDefault(); create.mutate(); }}>
        <h3>{t.staffAdd}</h3>
        <div className="field">
          <Label.Root htmlFor="staff-email">{t.email}</Label.Root>
          <input id="staff-email" type="email" value={email} onChange={(event) => setEmail(event.target.value)} />
        </div>
        <div className="field">
          <Label.Root htmlFor="staff-password">{t.staffPassword}</Label.Root>
          <input id="staff-password" type="password" value={password} onChange={(event) => setPassword(event.target.value)} />
        </div>
        <p className="muted text-sm">{t.passwordPolicy}</p>
        {passwordRuleState(password).filled ? (
          <p className="text-sm" role="status">
            {passwordRuleState(password).lengthOk ? t.passwordRuleLength : t.passwordTooShort}
          </p>
        ) : null}
        {create.isError ? (
          <p role="alert">
            {create.error instanceof ApiError && create.error.fieldErrors.password
              ? create.error.fieldErrors.password
              : create.error instanceof ApiError && create.error.code === "VALIDATION"
                ? t.passwordPolicy
                : t.genericError}
          </p>
        ) : null}
        {notice ? <p role="status">{notice}</p> : null}
        <button className="btn" type="submit" disabled={create.isPending || !passwordRuleState(password).lengthOk}>{t.staffAdd}</button>
      </form>
      {staff.data.items.length === 0 ? <p className="muted">{t.staffEmpty}</p> : null}
      <ul className="space-y-3">
        {staff.data.items.map((member) => (
          <li key={member.id} className="panel rounded-2xl p-4">
            <p>{member.email}</p>
            <p className="muted text-sm">{member.status}</p>
            <div className="mt-3 flex flex-wrap gap-2">
              <button className="btn secondary" type="button" disabled={patch.isPending} onClick={() => patch.mutate({ id: member.id, status: member.status === "ACTIVE" ? "DISABLED" : "ACTIVE" })}>
                {member.status === "ACTIVE" ? t.staffDisable : t.staffEnable}
              </button>
              <input className="min-h-11 rounded-lg border border-[var(--line)] bg-transparent px-3" type="password" aria-label={t.staffReset} value={reset} onChange={(event) => setReset(event.target.value)} />
              <button className="btn secondary" type="button" disabled={patch.isPending || !passwordRuleState(reset).lengthOk} onClick={() => patch.mutate({ id: member.id, password: reset })}>{t.staffReset}</button>
            </div>
          </li>
        ))}
      </ul>
    </div>
  );
}
