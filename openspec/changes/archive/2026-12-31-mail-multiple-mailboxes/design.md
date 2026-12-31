# Design

## Context

`core.mailboxes` has `owner_user_id` as its primary key, so one mailbox per user is built into the schema. `core.mailbox_folders` refers to it. `core.mails` belongs to a user, not to a mailbox, and is unique per user and Message-ID. Handlers such as vacation rental act with the rights of `owner_user_id`. Accounts, properties and units are already shared through `core.object_shares`, `SharingService` and `ShareDialog`.

## Goals / Non-Goals

**Goals:**
- Existing mailboxes and mails survive and keep fetching without user action or repeated downloads.
- Sharing uses the existing per-object model.
- Sharing a mailbox never widens rights on units, bookings or statements.

**Non-Goals:**
- Transferring a mailbox to another person.
- Showing which of several mailboxes received a second copy of the same mail.

## Decisions

### D1: Mailboxes get their own ID
`core.mailboxes` gets `id` (identity) as primary key and `name`; `owner_user_id` stays as a plain, non-unique reference. `core.mailbox_folders` is keyed by `(mailbox_id, name)`. `core.mails` gets a nullable `mailbox_id` with `ON DELETE SET NULL`. The migration names each existing mailbox after its user name on the mail server, points folders and mails to it, and adds an `OWNER` share for its user. Mails of users who removed their mailbox keep `mailbox_id` empty.

### D2: One owner, who is also the acting user
The shareable type `mailbox` allows only `VIEWER` and `EDITOR` to be granted; the creator is the only `OWNER`. Handlers keep running with the rights of `owner_user_id`. Several owners were rejected: the acting user could then lose access or change silently, and a second person could redirect the stored password's mailbox. The existing "last owner" rule keeps the owner in place. The message for a role that is not allowed becomes specific to the type.

### D3: Access to mails
A mail is visible to a user with any role on its mailbox, and a mail without a mailbox only to its `owner_user_id`. Retry, ignore, delete, assigning a unit and starting a fetch need `EDITOR`. Missing access answers „Mail nicht gefunden“ (404), a role that is too low 403. Viewers and editors get the mailbox's name, state and last fetch, but not host, user name, folders or export consent.

### D4: A mail stays unique per owner
The unique key `(owner_user_id, message_id)` stays. A mail that arrives in two mailboxes of the same person is stored and processed once, in the mailbox that fetched it first. Uniqueness per mailbox was rejected because the same booking mail would be processed twice and attached twice.

### D5: Assigning a unit in a shared mailbox
The mapping stays per mailbox owner (`unit_mappings.owner_user_id`). An editor needs `EDITOR` on the mailbox and on the unit, and the mailbox owner needs `EDITOR` on the unit too; otherwise the assignment is rejected instead of leaving a mapping that never works. Only waiting mails in mailboxes the acting user may edit are processed again.

### D6: Links to records
A handler can say whether a user may open a linked record. The inbox leaves the link out if not, so a viewer without a share on the unit sees „Buchung angelegt“ but no „Zur Buchung“.

### D7: Fetches and notifications
Fetch runs are kept per mailbox ID. The poller goes through all enabled mailboxes. „E-Mails brauchen Aufmerksamkeit“ goes to the owner and all editors and names the mailbox; „Postfach-Abruf fehlgeschlagen“ goes to the owner only, since only they can fix it.

### D8: API and page
`/api/mail/mailboxes` lists (with the settings only for the owner) and creates; `/{id}` changes and deletes; `/fetch-status` answers for all visible mailboxes at once; `/{id}/poll`, `/{id}/fetch-older`, `/{id}/folders` and `/{id}/export-consent` replace the single-mailbox paths. A folder list for a mailbox not saved yet is at `/api/mail/mailbox-folders`. The inbox stays one endpoint. `/api/vacationrental/mail/assignable-units` lists the units both persons may edit (D5). The page shows one row per mailbox with its state, „Jetzt abrufen“, „Freigaben“ and „Einstellungen“; the settings open in a dialog, and the date for older mails at the mailbox, because editors may fetch too. Shares use the generic `/api/shares/mailbox/{id}` and `ShareDialog` with its own description.

### D9: Export
The filter takes mailbox IDs. Consent stays a column on the mailbox. `core.mail_exports` gets a nullable `mailbox_id` and the mailbox name at the time of the export; older rows get the user's mailbox, so its owner still sees the last export, and no name.

## Risks / Trade-offs

- [Shared users see guest data and invoices in mails, even of units they have no rights on] → the share dialog says so.
- [The primary key of a table with real data changes] → one transactional migration, a migration test with existing mailboxes, folders, mails and consents, and a backup before the update.
- [An editor's delete removes the mail for everyone] → the confirmation says so for shared mailboxes.
- [A mail sent to two mailboxes of one person shows in only one, so someone who shares only the other does not see it] → accepted (D4).

## Migration Plan

One new Flyway migration in the core folder does all steps in one transaction. No row is deleted. The previous version does not start on the new schema; going back means restoring the backup taken before the update.
