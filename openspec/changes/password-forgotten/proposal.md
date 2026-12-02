# Proposal

## Why

A user who forgot their password depends on an admin today, who has to trigger a reset (change user-invitations). The sign-in page should offer „Passwort vergessen?“ so they can get a link themselves.

## What Changes

- Link „Passwort vergessen?“ on the sign-in page: the user enters username or e-mail address and always gets the same answer, so the page does not reveal which accounts exist.
- An existing, enabled account with an address receives a mail with a link valid for 1 hour, at most 3 per hour and account. The mail is sent in the background, so the answer time does not reveal it either.
- The old password keeps working until the link is used; two-factor authentication stays, so a new password alone does not sign anyone in.
- A forgot-password link does not touch an open invitation or an admin's reset link; invited users who have not chosen a password yet get no forgot-password mail.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `authentication`: requesting a password link oneself; the link rules allow this kind of link next to an admin's.

## Impact

- Backend, `core/users`: endpoint `POST /api/auth/password-forgotten`, link purpose `FORGOT` (migration widens the check), sending after commit.
- Frontend: sign-in page link and form; the page „Passwort festlegen“ for this kind of link.
- End-to-end: forgot, mail, new password, sign-in with the second factor.
