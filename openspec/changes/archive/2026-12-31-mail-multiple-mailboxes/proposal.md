# Proposal

Issue: #66

## Why

A user can set up only one IMAP mailbox, and nobody else sees its mails. People who receive agency mails at several addresses, or who manage rentals together, cannot work in one shared inbox.

## What Changes

- A user can set up several mailboxes, each with a name, its own connection, folders, cut-off date and on/off switch.
- The person who set up a mailbox can share it with other users: „Lesen“ shows its mails, „Bearbeiten“ also allows working with them and starting a fetch. Settings, password, export consent and shares stay with the person who set it up.
- The inbox lists the mails of all own and shared mailboxes together, with a column and a filter „Postfach“.
- Mails keep being processed with the rights of the person who set up the mailbox. Sharing a mailbox gives no rights on units or bookings, and sharing a unit gives none on the mailbox.
- Notifications about mails that need attention also go to users with „Bearbeiten“.
- The admin export offers mailboxes one by one, each with its own consent.
- **BREAKING (database):** mailboxes get their own ID as primary key instead of the user's ID. Existing mailboxes, folders, mails and consents are kept; after the update the previous version can no longer run on the database.

Not included: passing a mailbox on to another person, several people with „Vollzugriff“, and rules that send mails of one mailbox to different people.

## Capabilities

### New Capabilities

### Modified Capabilities
- `mail-inbox`: several mailboxes per user, sharing, one inbox across mailboxes, fetches and notifications per mailbox.
- `booking-mails`: who may assign a unit to a mail of a shared mailbox.
- `mail-export`: consent, choice and log per mailbox.

## Impact

- Backend: `core.mail`, a new shareable type `mailbox` in `core.object_shares`, `BookingMailController`; a new Flyway migration that restructures `core.mailboxes` and `core.mailbox_folders` and extends `core.mails` and `core.mail_exports`.
- API: `/api/mail/mailbox` becomes `/api/mail/mailboxes/{id}`; only the own frontend uses it.
- Frontend: inbox page, mailbox settings, share dialog texts, mail export page, dashboard tile.
- Tests and e2e helpers that set up a mailbox, `e2e/COVERAGE.md`, `README.md`.
