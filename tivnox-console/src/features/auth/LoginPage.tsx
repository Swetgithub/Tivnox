import * as Label from "@radix-ui/react-label";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { Link, useNavigate, useSearchParams } from "react-router";
import { z } from "zod";
import { BorderBeam } from "../../components/fx/BorderBeam";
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
  const [showPassword, setShowPassword] = useState(false);
  const [waitSeconds, setWaitSeconds] = useState(0);
  const form = useForm<LoginValues>({
    defaultValues: { email: "", password: "", totp: "" },
    resolver: zodResolver(schema),
  });
  const login = useMutation({
    mutationFn: (values: LoginValues) => api.login(values.email, values.password, needsTotp ? values.totp : undefined),
    onSuccess: async () => {
      const me = await api.me();
      queryClient.setQueryData(["me"], me);
      if (me.mustChangePassword) {
        void navigate("/change-password");
        return;
      }
      void navigate(me.role === "PLATFORM_ADMIN" ? "/platform" : "/");
    },
    onError: (reason) => {
      setAccessToken(null);
      if (reason instanceof ApiError && reason.code === "TOTP_REQUIRED") {
        setNeedsTotp(true);
        setError("");
        return;
      }
      if (reason instanceof ApiError && reason.code === "TOTP_INVALID") {
        setNeedsTotp(true);
        setError(t.totpInvalid);
        return;
      }
      if (reason instanceof ApiError && (reason.status === 429 || reason.code === "RATE_LIMITED")) {
        const seconds = reason.retryAfter ?? 60;
        setWaitSeconds(seconds);
        setError(t.rateLimitedWait.replace("{n}", String(seconds)));
        return;
      }
      if (reason instanceof ApiError && reason.fieldErrors.email) {
        form.setError("email", { message: t.loginError });
      }
      setError(t.loginBanner);
    },
  });

  useEffect(() => {
    if (waitSeconds <= 0) {
      return;
    }
    const timer = window.setTimeout(() => {
      setWaitSeconds((current) => {
        const next = current - 1;
        if (next <= 0) {
          setError("");
          return 0;
        }
        setError(t.rateLimitedWait.replace("{n}", String(next)));
        return next;
      });
    }, 1000);
    return () => window.clearTimeout(timer);
  }, [waitSeconds]);

  const blocked = login.isPending || waitSeconds > 0;

  return (
    <main className="auth-shell">
      <div className="auth-card glass-card">
        <BorderBeam color="#d7c4a3" />
        <h1 className="text-3xl">
          <Link to="/login">{t.product}</Link>
        </h1>
        <p className="muted mt-2 text-sm">{t.loginSubtitle}</p>
        {params.get("idle") ? <p className="mt-4 text-sm" role="status">{t.idle}</p> : null}
        <form
          className="mt-8 space-y-4"
          onSubmit={form.handleSubmit((values) => {
            if (needsTotp && (!values.totp || values.totp.trim().length < 6)) {
              setError(t.totpInstruction);
              return;
            }
            login.mutate(values);
          })}
        >
          {needsTotp ? (
            <div className="field">
              <p className="text-sm">{t.totpInstruction}</p>
              <Label.Root htmlFor="totp">{t.twoFactorCode}</Label.Root>
              <input id="totp" inputMode="numeric" autoComplete="one-time-code" autoFocus {...form.register("totp")} />
              <button
                className="btn secondary"
                type="button"
                onClick={() => {
                  setNeedsTotp(false);
                  setError("");
                  form.setValue("totp", "");
                }}
              >
                {t.backToSignIn}
              </button>
            </div>
          ) : (
            <>
              <div className="field">
                <Label.Root htmlFor="email">{t.email}</Label.Root>
                <input id="email" type="email" autoComplete="username" {...form.register("email")} />
                {form.formState.errors.email ? <p className="text-sm" role="alert">{form.formState.errors.email.message}</p> : null}
              </div>
              <div className="field">
                <Label.Root htmlFor="password">{t.password}</Label.Root>
                <div className="password-row">
                  <input id="password" type={showPassword ? "text" : "password"} autoComplete="current-password" {...form.register("password")} />
                  <button className="btn secondary" type="button" onClick={() => setShowPassword((value) => !value)}>
                    {showPassword ? t.hidePassword : t.showPassword}
                  </button>
                </div>
                {form.formState.errors.password ? <p className="text-sm" role="alert">{form.formState.errors.password.message}</p> : null}
              </div>
            </>
          )}
          {error ? (
            <p className="banner px-4 py-3 text-sm" role="alert">
              {error}
            </p>
          ) : null}
          <button className="btn shimmer w-full" type="submit" disabled={blocked}>
            {login.isPending ? t.signingIn : t.signIn}
          </button>
        </form>
        {needsTotp ? null : <p className="mt-6 text-sm"><Link to="/forgot">{t.forgotPassword}</Link></p>}
      </div>
    </main>
  );
}
