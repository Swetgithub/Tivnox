# ADR 0014 — Console visual effects without a new runtime library

The Console redesign needs beams, shimmer, tickers, and fade-in. Magic UI's published components use Motion. Section 5.2 and the engineering charter forbid a new library without a written reason, and the initial JavaScript budget is 200 KB gzipped.

The effects are CSS keyframes plus small React hooks in `tivnox-console/src/components/fx/`. Motion, clsx, and tailwind-merge were not added. `prefers-reduced-motion` turns the animations off. Measured production JavaScript was 193.94 KB gzipped before this redesign and 197.72 KB gzipped after `npm run build` on 2026-12-26.
