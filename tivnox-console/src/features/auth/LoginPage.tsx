import * as Label from "@radix-ui/react-label";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { Link, useNavigate, useSearchParams } from "react-router";
import { z } from "zod";
import { ApiError, api } from "../../lib/api";
import { zodResolver } from "../../lib/form";
import { t } from "../../lib/strings";
import { setAccessToken } from "../../lib/token";

const schema = z.object({
  email: z.string().trim().min(3, t.required),
  password: z.string().min(1, t.required),
  totp: z.string().optional(),
});

type LoginValues = z.infer<typeof schema>;

export function LoginPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [params] = useSearchParams();
  const [error, setError] = useState("");
  const [needsTotp, setNeedsTotp] = useState(false);
  const form = useForm<LoginValues>({
    defaultValues: { email: "", password: "" },
    resolver: zodResolver(schema),
  });
  const login = useMutation({
    mutationFn: (values: LoginValues) => api.login(values.email, values.password, values.totp),
    onSuccess: async () => {
      const me = await api.me();
      queryClient.setQueryData(["me"], me);
      void navigate("/");
    },
    onError: (reason) => {
      setAccessToken(null);
      if (reason instanceof ApiError && reason.code === "TOTP_REQUIRED") {
        setNeedsTotp(true);
        setError(t.totpStep);
        return;
      }
      if (reason instanceof ApiError && (reason.status === 429 || reason.code === "RATE_LIMITED")) {
        setError(t.rateLimited);
        return;
      }
      setError(t.loginError);
    },
  });

  return (
    <main className="mx-auto flex min-h-screen max-w-md flex-col justify-center p-6">
      <h1 className="text-3xl">{t.product}</h1>
      <p className="muted mt-2 text-sm">{t.pairStep3}</p>
      {params.get("idle") ? <p className="mt-4 text-sm" role="status">{t.idle}</p> : null}
      <form className="mt-8 space-y-4" onSubmit={form.handleSubmit((values) => login.mutate(values))}>
        <div className="field">
          <Label.Root htmlFor="email">{t.email}</Label.Root>
          <input id="email" type="email" autoComplete="username" {...form.register("email")} />
        </div>
        <div className="field">
          <Label.Root htmlFor="password">{t.password}</Label.Root>
          <input id="password" type="password" autoComplete="current-password" {...form.register("password")} />
        </div>
        {needsTotp ? (
          <div className="field">
            <Label.Root htmlFor="totp">{t.twoFactorCode}</Label.Root>
            <input id="totp" inputMode="numeric" autoComplete="one-time-code" {...form.register("totp")} />
          </div>
        ) : null}
        {error ? <p role="alert">{error}</p> : null}
        <button className="btn w-full" type="submit" disabled={login.isPending}>
          {login.isPending ? t.signingIn : t.signIn}
        </button>
      </form>
      <p className="sr-only">
        <Link to="/">{t.product}</Link>
      </p>
    </main>
  );
}
