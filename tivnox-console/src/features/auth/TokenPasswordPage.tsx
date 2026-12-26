import * as Label from "@radix-ui/react-label";
import { useMutation } from "@tanstack/react-query";
import { useState } from "react";
import { Link, useSearchParams } from "react-router";
import { ApiError, api } from "../../lib/api";
import { passwordRuleState } from "../../lib/passwordRules";
import { t } from "../../lib/strings";

export function TokenPasswordPage({ mode }: { mode: "invite" | "reset" }) {
  const [params] = useSearchParams();
  const token = params.get("token") ?? "";
  const [password, setPassword] = useState("");
  const [done, setDone] = useState(false);
  const rules = passwordRuleState(password);
  const save = useMutation({
    mutationFn: () => (mode === "invite" ? api.acceptInvite(token, password) : api.reset(token, password)),
    onSuccess: () => setDone(true),
  });
  return (
    <main className="auth-shell">
      <div className="auth-card glass-card">
        <h1 className="text-3xl">
          <Link to="/login">{t.product}</Link>
        </h1>
        <h2 className="mt-6 text-xl">{mode === "invite" ? t.inviteTitle : t.resetTitle}</h2>
        {done ? (
          <p className="mt-6" role="status">
            {t.passwordSet} <Link to="/login">{t.signIn}</Link>
          </p>
        ) : (
          <form className="mt-8 space-y-4" onSubmit={(event) => { event.preventDefault(); save.mutate(); }}>
            <div className="field">
              <Label.Root htmlFor="new-password">{t.newPassword}</Label.Root>
              <input id="new-password" type="password" autoComplete="new-password" value={password} onChange={(event) => setPassword(event.target.value)} />
            </div>
            <p className="muted text-sm">{rules.lengthOk ? t.passwordRuleLength : t.passwordPolicy}</p>
            {save.isError ? (
              <p role="alert">{save.error instanceof ApiError && save.error.code === "TOKEN_INVALID" ? t.tokenInvalid : t.genericError}</p>
            ) : null}
            <button className="btn shimmer w-full" type="submit" disabled={save.isPending || !rules.lengthOk || token.length < 8}>{t.setPassword}</button>
          </form>
        )}
        {done ? null : <p className="mt-6 text-sm"><Link to="/login">{t.signIn}</Link></p>}
      </div>
    </main>
  );
}
