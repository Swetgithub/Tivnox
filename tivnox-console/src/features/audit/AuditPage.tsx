import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Link } from "react-router";
import { StateBlock } from "../../components/ui";
import { api } from "../../lib/api";
import { t } from "../../lib/strings";
import { formatDateTime } from "../../lib/time";
import { useMe } from "../auth/session";

export function AuditPage() {
  const me = useMe();
  const audit = useQuery({ queryKey: ["audit"], queryFn: () => api.audit(), enabled: me.role === "OWNER" });
  const [filter, setFilter] = useState("");
  if (me.role !== "OWNER") {
    return <StateBlock title={t.ownerOnly} />;
  }
  if (audit.isPending) {
    return <StateBlock title={t.loading} />;
  }
  if (audit.isError) {
    return <StateBlock title={t.genericError} action={{ label: t.retry, onClick: () => void audit.refetch() }} />;
  }
  const needle = filter.trim().toLowerCase();
  const rows = audit.data.items.filter((row) =>
    needle.length === 0 || `${row.action} ${row.actor_type} ${row.target_type}`.toLowerCase().includes(needle),
  );
  return (
    <div>
      <p className="text-sm"><Link to="/">{t.backHome}</Link></p>
      <h2 className="text-xl">{t.auditTitle}</h2>
      <label className="field mt-4 max-w-sm text-sm">
        {t.auditFilter}
        <input value={filter} onChange={(event) => setFilter(event.target.value)} />
      </label>
      {rows.length === 0 ? <p className="muted mt-6">{t.auditEmpty}</p> : null}
      <div className="mt-4 overflow-x-auto">
        <table className="w-full text-left text-sm">
          <thead>
            <tr className="muted">
              <th className="py-2 pr-3">{t.auditWhen}</th>
              <th className="py-2 pr-3">{t.auditAction}</th>
              <th className="py-2 pr-3">{t.auditActor}</th>
              <th className="py-2">{t.auditTarget}</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.id} className="border-t border-[var(--line)]">
                <td className="py-2 pr-3">{formatDateTime(row.created_at)}</td>
                <td className="py-2 pr-3">{row.action}</td>
                <td className="py-2 pr-3">{row.actor_type}</td>
                <td className="py-2">{row.target_type}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
