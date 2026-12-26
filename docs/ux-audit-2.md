# Console UX audit 2 (2026-12-26)

Walked with Playwright on the local Console. Real phones and TVs were not used. Severity 1 blocks a counter task. Severity 2 confuses the owner.

## Pages walked

Login, forgot password, reset password, master screen, add station, staff, audit, account, 404, platform parlors, platform admins, forced password change, session idle query.

## Severity 1 and 2 fixed in this pass

1. Login showed the pairing sentence `3. Name the station. It stays paired after a power cut.` The page now uses `loginSubtitle`. A Vitest case fails if LoginPage names `pairStep3`.
2. Unknown routes redirected to `/` and could bounce a signed-out visitor. `/missing` now shows a 404 with a way to sign in or go home.
3. Login is two steps. A wrong password and a wrong authenticator code show different messages. Password has a show or hide toggle.
4. Staff, audit, account, and platform pages have a way back.
5. A newly created owner with a temporary password must change it before any other Console page.
6. Platform admin can create, edit, disable, enable, and archive an owner on `/platform/admins`.
7. Signed-in pages followed the system light theme. The Console now starts dark. Light theme stays on the header toggle.
8. Reset password with no token had no clear Sign in link. The page now shows Sign in.
9. The 404 page showed two sign-in links. It now shows one way out.
10. Platform parlors stayed on the loading skeleton when TOTP was not required and not enrolled. The list now loads when `requireTwoFactor` is false.
11. The station sheet Close control sat under the test-mode banner. The sheet now sits above that banner.

## Remaining severity 3

- Audit still filters only the loaded page.
- Two-factor setup still shows the raw secret with no QR image.
- History rows still show the raw state name.
- Real 360px hardware was not used.
- Real TVs were not used.
