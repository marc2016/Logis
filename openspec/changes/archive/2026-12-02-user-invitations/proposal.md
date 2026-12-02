# Proposal

## Why

Today an admin creates a user with an initial password and has to pass that password on, and a reset works the same way. Passwords travel through messengers or notes. An invitation by mail lets the person choose their own password, and the admin never knows it.

## What Changes

- **BREAKING (admin interface):** „Benutzer anlegen“ becomes „Benutzer einladen“: username, display name, e-mail address and role, no initial password. The system creates the user and mails a link valid for 7 days. The link opens a page on which the person chooses their password; then they sign in and set up two-factor authentication as before.
- „Einladung erneut senden“ for invited users who have not chosen a password yet; the list shows them as „Einladung offen“. A new link makes the previous one invalid.
- **BREAKING (admin interface):** „Passwort zurücksetzen“ sends a link valid for 24 hours instead of asking for a new password. The old password stops working at once, and all sessions and remembered devices end.
- Inviting and resetting need the outgoing mail server and the public address of Logis; without them the admin gets a message and nothing changes.
- Existing users, their passwords and the initial admin are not affected.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `user-management`: creating users by invitation; password reset by link.
- `authentication`: choosing a password through a link.

## Impact

- Backend, `core/users` and `core/auth`: new table for links (migration), invitation and reset service, public endpoints to read and use a link, mail texts.
- Frontend: user management dialog and actions, public page „Passwort festlegen“.
- End-to-end: invitation through the e-mail of the test mail server up to the first sign-in; `admin.spec.ts` adapted.
