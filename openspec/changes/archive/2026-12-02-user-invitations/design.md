# Design

## Context

See proposal.md. Users live in `core.users` (`password_hash` NOT NULL, `password_change_required`). Outgoing mail goes through `MailSender` (`configured()`, `send`). The public address is `logis.auth.public-url` (empty in development without it). Sessions end through `User.invalidateSessions()`; remembered devices are forgotten together with the session version as in today's reset.

## Decisions

### D1: Table `core.password_links`

`id`, `user_id` (FK, cascade), `token_hash` (SHA-256 hex, unique), `purpose` (`INVITE`/`RESET`), `expires_at`, `used_at`, `created_at`. A new link deletes the user's older unused links, so only the newest works. The token is 32 random bytes, base64url, sent only in the mail.

### D2: Invite and reset

`UserAdminService.invite(...)` checks name and address, requires `MailSender.configured()` and a public URL, creates the user with the hash of a random 32-byte secret nobody knows (`password_hash` stays NOT NULL), `password_change_required = false`, creates the link and sends the mail in the same transaction: a failed send rolls the user back. `resetPassword(id)` does the same check, sets a fresh random hash, clears the lockout, invalidates sessions and remembered devices, and sends a RESET link. `resendInvitation(id)` is allowed only while the user has never signed in and still has an open INVITE link or none used.

„Einladung offen“ in the list: the user never signed in (`last_login_at IS NULL`) and has no used link. The user view gets `invitationPending`.

### D3: Public endpoints

`GET /api/auth/password-link/{token}` → `{username, purpose}` or 410 with the message of the spec; `POST` with `{password}` → sets the hash, `password_change_required = false`, marks the link used, invalidates sessions → 204. Both are permitted without sign-in in `SecurityConfiguration`; CSRF stays on (the SPA has the cookie before signing in, like on the sign-in page). Attempts are not rate-limited further: a token has 256 bits.

### D4: Mails

German plain text: „Einladung zu Logis“ / „Neues Passwort für Logis“ with the username, the link `<public-url>/passwort/<token>` and the validity.

### D5: Frontend

User management: dialog „Benutzer einladen“ without password; row actions „Einladung erneut senden“ (pending only) and „Passwort zurücksetzen“ as a confirmation. Public route `/passwort/:token` outside the app shell with two password fields and the result page leading to sign-in.

## Risks / Trade-offs

- [No mail server configured] → inviting and resetting are refused with a clear message; the initial admin still signs in with the configured password.
- [Mail lost or in spam] → „Einladung erneut senden“; a reset can be repeated.

## Migration Plan

New table only. Existing users keep their passwords; `password_change_required` stays as it is for users created before. Rollback: older versions ignore the table.
