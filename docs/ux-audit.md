# Console UX audit (2026-12-18)

Checked against the running Console screens. Real phones and TVs were not used. Severity 1 blocks a counter task. Severity 2 confuses the owner or can double-charge time.

## Pages

| Page | Validation | Error text | Loading | Empty | Success | Keyboard | 360px | Double-click | Session expiry |
|---|---|---|---|---|---|---|---|---|---|
| Login | Email and password required | Generic banner. Rate limit counts down | Submit shows Signing in | n/a | Navigates home | Labels and submit | Form is single column | Submit disabled while pending | Idle query `?idle=1` |
| Master | n/a | Retry block | State block | Pairing steps | Live chips | Cards are buttons | One column under 360px | Add station opens a dialog | Failed refresh goes to login |
| Add station | 6 digits, paste stripped, live error | Pairing failed, name taken, occupied | Pairing… | n/a | Paired message | Labels | Dialog width fits | Pair disabled until 6 digits and while pending | Same |
| Station detail | Paid 1–720, extra 0–60, extend 1–720 | Gate reasons and command result | Loading line | No session | Command applied text | Close, Confirm, Cancel | Sheet is full width | Start, extend, lock, unlink confirm disable while pending | Same |
| Staff | Password 12+ live | Policy or generic | State block | No staff yet | Created notice | Labels | Stacks | Add, disable, reset disable while pending | Same |
| Audit | Filter is local | Retry block | State block | No rows | n/a | Filter input | Table scrolls | n/a | Same |
| Account | Password 12+ live | Policy or generic | Settings loading | n/a | Saved / changed | Labels | Single column | Buttons disable while pending | Password change returns to login |

## Fixed in this pass (severity 1 and 2)

1. Minutes ran as seconds when the dev profile was on. Scale is now explicit. (B1)
2. Remaining and extra time now come from server timestamps. (B2)
3. After Extend, Lock now could stay disabled, and a double refresh could log the owner out. Pending recovers after 15 seconds. (B3)
4. Pairing, password, and login errors are visible and specific, without saying whether the email exists. (B4)
5. Logo goes home. Inner pages have Back to stations. The leftover Done status is gone. (B5)
6. Lock confirm, unlink confirm, and staff actions ignore a second click while the first is in flight.
7. Custom paid, extra, and extend values are checked before the request.
8. A failed refresh sends the owner to login instead of leaving a dead screen.
9. Station grid collapses to one column at 360px.

## Backlog (severity 3)

- Audit filters only the loaded page. The server has no filter query.
- No automated WCAG scan.
- Two-factor setup still shows the raw secret and URI with no QR image.
- History rows show the raw state name.
- Staff reset uses one shared password field for every row.
- PWA install on a real phone is unverified.
- Console idle logout is 8 hours and was not timed in this pass.
- Real 360px hardware was not used. The CSS rule was read, not photographed on a phone.
