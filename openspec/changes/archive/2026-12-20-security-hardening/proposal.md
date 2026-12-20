# Proposal

## Why

A security review of `main` on 2026-12-20 found that a taken-over session or an admin could move an account to another e-mail address and take it over, that wrong passwords could keep a user out even of passkey sign-in, that any user could change agencies others rely on, and that the backend ran on framework releases without security updates. This change closes those gaps.

## What Changes

- Generating new recovery codes and confirming a new own e-mail address require the current password.
- Account steps that check the current password get the same per-IP request limit as the sign-in.
- A lockout no longer blocks sign-in with a passkey; failed passkey attempts still count.
- **BREAKING** An admin may set a user's address only while the user has none or the invitation is still open. Users receive a mail when an admin resets their two-factor authentication.
- **BREAKING** Only users whose own units are the only ones using an agency, and admins, may rename, archive, merge, delete an agency or change its mail names and contact address. The list shows whether the user may change an agency.
- The stored IMAP password is only reused for the same host, username, port and encryption; installation-internal hosts are rejected as IMAP servers.
- Deployment: the session cookie is marked Secure (configurable for plain-http test stacks), nginx runs unprivileged on container port 8080, calendar feed paths are not written to the access log, Dependabot updates are configured.
- Dependencies: Tomcat 10.1.63, PostgreSQL driver 42.7.15, jsoup 1.24.1, PDFBox 3.0.8, frontend `npm audit fix`.

## Capabilities

### New Capabilities

(none)

### Modified Capabilities

- `authentication`: recovery codes and own address need the current password; passkeys work despite a lockout; rate limit for password-checking account steps.
- `user-management`: admin address changes limited; notice about a reset second factor.
- `agencies`: changes limited to sole users and admins.
- `mail-inbox`: stored password reuse and internal hosts.
- `deployment`: secure session cookie, unprivileged web server, calendar feed logging, dependency updates.

## Impact

Backend auth, users, mail and vacation-rental agency services; account, admin users and agencies pages; nginx config, frontend image, `compose.yml` (container port 8080, `LOGIS_SESSION_COOKIE_SECURE`), `.github/dependabot.yml`. No database migration.
