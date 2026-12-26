import * as Label from "@radix-ui/react-label";
import { useMutation } from "@tanstack/react-query";
import { useState } from "react";
import { Link } from "react-router";
import { api } from "../../lib/api";
import { t } from "../../lib/strings";

export function ForgotPage() {
  const [email, setEmail] = useState("");
  const [done, setDone] = useState(false);
  const send = useMutation({
    mutationFn: () => api.forgot(email),
    onSuccess: () => setDone(true),
  });
  return (
    <main className="auth-shell">
      <div className="auth-card glass-card">
        <h1 className="text-3xl">
          <Link to="/login">{t.product}</Link>
        </h1>
        <h2 className="mt-6 text-xl">{t.forgotTitle}</h2>
        <p className="muted mt-2 text-sm">{t.forgotBody}</p>
        {done ? (
          <p className="mt-6" role="status">{t.forgotSent}</p>
        ) : (
          <form className="mt-8 space-y-4" onSubmit={(event) => { event.preventDefault(); send.mutate(); }}>
            <div className="field">
              <Label.Root htmlFor="forgot-email">{t.email}</Label.Root>
              <input id="forgot-email" type="email" autoComplete="username" value={email} onChange={(event) => setEmail(event.target.value)} />
            </div>
            {send.isError ? <p role="alert">{t.genericError}</p> : null}
            <button className="btn shimmer w-full" type="submit" disabled={send.isPending || email.trim().length < 3}>{t.sendReset}</button>
          </form>
        )}
        <p className="mt-6 text-sm"><Link to="/login">{t.signIn}</Link></p>
      </div>
    </main>
  );
}
