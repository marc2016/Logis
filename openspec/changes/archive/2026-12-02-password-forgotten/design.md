# Design

## Context

See proposal.md. `PasswordLinks` (change user-invitations) creates links with purposes `INVITE` and `RESET`, deletes a user's open links on each new one and sends the mail in the request's transaction. nginx already limits `/api/auth/password…` per IP.

## Decisions

### D1: Purpose `FORGOT`

New migration widens the check of `core.password_links.purpose` to `FORGOT`. A FORGOT link replaces only the user's open FORGOT links; INVITE and RESET replace all open links as before. Validity 1 hour. Using any link sets the password; for FORGOT nothing else changes (two-factor stays; sessions end as for every link).

### D2: Endpoint and timing

`POST /api/auth/password-forgotten` `{login}` always answers 204. It looks up enabled users by username (ignoring case) or by e-mail address (ignoring case; every matching account), skipping users without address, with a pending invitation, or with 3 FORGOT links created in the last hour. Without mail server or public address it does nothing. The link row is written in the request; the mail is sent after commit on the application task executor, so neither the answer nor its time depends on the account. A failed send is logged.

### D3: Frontend

„Passwort vergessen?“ below the password field opens a small form on the sign-in page (field „Benutzername oder E-Mail-Adresse“, button „Link anfordern“) and shows the fixed answer with „Zurück zur Anmeldung“. The page „Passwort festlegen“ treats `FORGOT` like `RESET`.

## Risks / Trade-offs

- [Mail bombing an address] → 3 mails per account and hour, plus the nginx limit per IP.
- [Account enumeration by timing] → mail sent after the answer; lookups are cheap and equal for both cases.

## Migration Plan

Widen the check constraint only; existing links stay valid.
