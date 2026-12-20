# Design

## Context

See proposal.md - Why. The fixes are small and independent; each keeps existing data and needs no migration.

## Goals / Non-Goals

**Goals:** close the account-takeover paths, the lockout denial of service and the cross-user agency changes; patch known-vulnerable dependencies; harden the container stack.

**Non-Goals:** the upgrade to Spring Boot 4 (its own change); encrypting backups and pinning GitHub Actions to commit SHAs (operator settings; Dependabot keeps actions current).

## Decisions

- **Password on confirm, not on request** for the address change: „Code erneut senden“ keeps working without the password, and the code plus password together decide. A wrong password counts as an attempt, so the 5-attempt limit also bounds password guessing. Alternative: password on request - rejected, the resend link would need it too.
- **Recovery codes** take the password in the request body, like passkey registration.
- **Admin address rule** uses the existing "invitation open" state instead of a confirmation flow for admin-set addresses: simpler and closes the reset-link path. Alternative: confirmation by the user - more UI for a rare case.
- **Passkeys bypass the lockout** instead of per-IP lockouts: a passkey cannot be guessed, so the lockout has no purpose there.
- **Agency edit rule** is computed from bookings (units the user can edit) and unit mappings (owned by the user); admins are recognised by the admin authority of the request, so a restored session does not qualify.
- **Second-factor check locks the user row** (`SELECT … FOR UPDATE`) so a code is used once under concurrency.
- **Dependency patches** through Maven properties (`tomcat.version`, `postgresql.version`) because Spring Boot 3.5 gets no more releases.
- **Unprivileged nginx** via `nginxinc/nginx-unprivileged` on 8080; the real-IP entrypoint script still writes its config there.

## Risks / Trade-offs

- [Operators who open Logis over plain http lose their session] → `LOGIS_SESSION_COOKIE_SECURE=false`; the deployment spec already requires TLS at the reverse proxy.
- [Shared agencies can no longer be cleaned up by users] → admins can; the dialog says so.
- [Changed container port] → only the compose mapping changes; the published host port is the same.

## Migration Plan

Pull the new images and `docker compose up -d`; no data changes. Rollback: previous image tag.
