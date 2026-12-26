import type { ButtonHTMLAttributes, ReactNode } from "react";

export function ShimmerButton({ children, className = "", ...props }: ButtonHTMLAttributes<HTMLButtonElement> & { children: ReactNode }) {
  return (
    <button className={`btn shimmer ${className}`} {...props}>
      {children}
    </button>
  );
}
