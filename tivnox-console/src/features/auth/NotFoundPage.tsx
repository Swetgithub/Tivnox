import { Link } from "react-router";
import { t } from "../../lib/strings";
import { getAccessToken } from "../../lib/token";

export function NotFoundPage() {
  const signedIn = Boolean(getAccessToken());
  return (
    <main className="auth-shell">
      <div className="auth-card glass-card">
        <h1 className="text-3xl">{t.product}</h1>
        <h2 className="mt-6 text-xl">{t.notFoundTitle}</h2>
        <p className="muted mt-2 text-sm">{t.notFoundBody}</p>
        <p className="mt-6 text-sm">
          <Link to={signedIn ? "/" : "/login"}>{signedIn ? t.goHome : t.goLogin}</Link>
        </p>
      </div>
    </main>
  );
}
