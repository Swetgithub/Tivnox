import { t } from "../lib/strings";
import type { ViewState } from "../lib/types";

function Icon({ state }: { state: ViewState }) {
  const common = { width: 14, height: 14, viewBox: "0 0 14 14", "aria-hidden": true as const };
  if (state === "RUNNING") {
    return (
      <svg {...common}>
        <circle cx="7" cy="7" r="5" fill="none" stroke="currentColor" strokeWidth="1.5" />
        <path d="M6 4.5v5l4-2.5z" fill="currentColor" />
      </svg>
    );
  }
  if (state === "RELEASED") {
    return (
      <svg {...common}>
        <rect x="3" y="6" width="8" height="6" rx="1" fill="none" stroke="currentColor" strokeWidth="1.5" />
        <path d="M5 6V4.2a2 2 0 0 1 3.6-1.2" fill="none" stroke="currentColor" strokeWidth="1.5" />
      </svg>
    );
  }
  if (state === "LOCKED" || state === "NO_DEVICE") {
    return (
      <svg {...common}>
        <rect x="3" y="6" width="8" height="6" rx="1" fill="none" stroke="currentColor" strokeWidth="1.5" />
        <path d="M5 6V4.5a2 2 0 0 1 4 0V6" fill="none" stroke="currentColor" strokeWidth="1.5" />
      </svg>
    );
  }
  if (state === "OFFLINE" || state === "EXPIRED") {
    return (
      <svg {...common}>
        <circle cx="7" cy="7" r="5" fill="none" stroke="currentColor" strokeWidth="1.5" />
        <path d="M4.5 4.5l5 5M9.5 4.5l-5 5" stroke="currentColor" strokeWidth="1.5" />
      </svg>
    );
  }
  return (
    <svg {...common}>
      <circle cx="7" cy="7" r="5" fill="none" stroke="currentColor" strokeWidth="1.5" />
      <path d="M7 4v3l2 1" fill="none" stroke="currentColor" strokeWidth="1.5" />
    </svg>
  );
}

export function StatusChip({ state, label }: { state: ViewState; label: string }) {
  return (
    <span className="chip" data-state={state}>
      <Icon state={state} />
      <span>{label}</span>
    </span>
  );
}

export function Banner({ children }: { children: string }) {
  return (
    <div className="banner px-4 py-3 text-sm" role="status">
      {children}
    </div>
  );
}

export function StateBlock({ title, action }: { title: string; action?: { label: string; onClick: () => void } }) {
  return (
    <div className="panel rounded-2xl p-8 text-center">
      <p>{title}</p>
      {action ? (
        <button className="btn mt-4" type="button" onClick={action.onClick}>
          {action.label}
        </button>
      ) : null}
    </div>
  );
}

export { t };
