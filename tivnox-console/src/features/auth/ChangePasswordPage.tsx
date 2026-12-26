import * as Label from "@radix-ui/react-label";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Link, useNavigate } from "react-router";
import { ApiError, api } from "../../lib/api";
import { passwordRuleState } from "../../lib/passwordRules";
import { t } from "../../lib/strings";
import { setAccessToken } from "../../lib/token";
import { useMe } from "./session";

export function ChangePasswordPage() {
  const me = useMe();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const rules = passwordRuleState(newPassword);
  const save = useMutation({
    mutationFn: () => api.password(currentPassword, newPassword),
    onSuccess: async () => {
      setAccessToken(null);
      queryClient.clear();
      void navigate("/login");
    },
  });
  return (
    <main className="auth-shell">
      <div className="auth-card glass-card">
        <h1 className="text-3xl">
          <Link to="/login">{t.product}</Link>
        </h1>
        <h2 className="mt-6 text-xl">{t.changePasswordTitle}</h2>
        <p className="muted mt-2 text-sm">{t.changePasswordBody}</p>
        <p className="muted mt-2 text-sm">{me.email}</p>
        <form className="mt-8 space-y-4" onSubmit={(event) => { event.preventDefault(); save.mutate(); }}>
          <div className="field">
            <Label.Root htmlFor="forced-current">{t.currentPassword}</Label.Root>
            <input id="forced-current" type="password" autoComplete="current-password" value={currentPassword} onChange={(event) => setCurrentPassword(event.target.value)} />
          </div>
          <div className="field">
            <Label.Root htmlFor="forced-new">{t.newPassword}</Label.Root>
            <input id="forced-new" type="password" autoComplete="new-password" value={newPassword} onChange={(event) => setNewPassword(event.target.value)} />
          </div>
          <p className="muted text-sm">{rules.lengthOk ? t.passwordRuleLength : t.passwordPolicy}</p>
          {save.isError ? (
            <p role="alert">
              {save.error instanceof ApiError && save.error.code === "VALIDATION" ? t.passwordPolicy : t.genericError}
            </p>
          ) : null}
          <button className="btn shimmer w-full" type="submit" disabled={save.isPending || !rules.lengthOk || currentPassword.length < 1}>
            {t.changePassword}
          </button>
        </form>
      </div>
    </main>
  );
}
