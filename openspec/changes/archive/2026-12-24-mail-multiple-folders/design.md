# Design

## Context

`core.mailboxes` holds one `folder` and one `last_poll_at`. A poll starts one day before `last_poll_at`, or at the cut-off date if that is later. `JakartaImapClient` opens one folder, searches it and hands mails one by one to a listener. Mails are unique per owner and Message-ID.

## Goals / Non-Goals

**Goals:**
- Existing mailboxes keep working without user action or repeated downloads.
- The stored password is sent only where the user already sent it.

**Non-Goals:**
- Patterns or "include subfolders" rules; the choice is an explicit list.
- Storing which folder a mail came from.

## Decisions

### D1: Own table for the folders
`core.mailbox_folders (owner_user_id, name, last_poll_at)`, primary key `(owner_user_id, name)`, deleted with the mailbox. The migration copies each mailbox's `folder` and `last_poll_at`. An array column was rejected because each folder needs its own time of the last fetch (D2).

`core.mailboxes.folder` stays in the database, unmapped, with its default. Nothing is dropped, so no existing data is lost; a later change can remove it.

### D2: Start date per folder
A poll computes the start per folder: the cut-off date, or one day before the folder's `last_poll_at` if later. A folder without `last_poll_at` starts at the cut-off date. Saving keeps the times of folders that stay chosen and clears all of them when host or username changes, since that is another mailbox. „Ältere Mails abrufen“ uses the chosen date for all folders and leaves the folder times alone. `mailboxes.last_poll_at` stays the time shown in the settings.

### D3: Folder list endpoint
`POST /api/mail/mailbox/folders` takes host, port, username, password and TLS from the form and returns `name`, `label`, `depth` and `selectable` per folder, in tree order. It is a POST because it carries a password. It shares the validation with saving: internal hosts are rejected, and an empty password uses the stored one only for the unchanged connection. Hierarchy comes from the server's separator, not from a fixed `/`. Folders marked `\Noselect` are not selectable. `INBOX` is compared without case.

### D4: One connection, folder after folder
The client opens one connection per fetch and first counts the matching mails of all folders, so the progress has one total that does not jump back. Then it reads the folders one after another, each read-only with PEEK as before. A `MessagingException` of one folder is collected; a lost connection or failed login ends the fetch. A run with failed folders ends as failed with „Abruf fehlgeschlagen für Ordner: …“, and only folders that succeeded get a new `last_poll_at`.

### D5: Saving tests the chosen folders
Saving opens the newly chosen folders and names one that cannot be opened. A folder chosen earlier that is gone does not block saving other settings; it is marked in the list.

### D6: Checkbox tree
A plain indented list of the existing `Checkbox`, scrolling when long, usable by keyboard and on phones. Before loading, the chosen folders are shown as ticked entries. A tree component was rejected: nothing needs to collapse at usual folder counts.

## Risks / Trade-offs

- [Same mail in several folders, e.g. "All mail" and "INBOX"] → the unique Message-ID keeps one entry; the second copy counts as checked.
- [A newly ticked folder with an old cut-off date takes long] → same as a first fetch today, with progress shown.
- [Many folders make each poll longer] → at most 100 folders can be chosen.

## Migration Plan

A new Flyway migration in the core folder creates and fills the table. Rolling back to the previous version works, because `mailboxes.folder` is still there; it then reads the folder chosen before the update.
