# Proposal

Issue: #57

## Why

The mail fetch reads exactly one IMAP folder, whose name has to be typed by hand. Users whose mail account sorts mails into several folders or subfolders miss mails or have to rebuild their filter rules.

## What Changes

- „Ordner laden“ in the mailbox settings loads the folder tree of the mail account; each folder, including subfolders, gets a checkbox. This replaces the text field „Ordner“.
- Every fetch („Jetzt abrufen“, „Ältere Mails abrufen“, regular poll) reads all ticked folders. A mail in several folders still appears once.
- A newly ticked folder is first fetched from the cut-off date. Today a changed folder silently continues from the last poll of the old one and misses earlier mails.
- A folder that is gone or unreadable no longer stops the whole fetch; the error names it.
- Existing mailboxes keep their folder.

Not included: ticking a folder does not include its subfolders, folders created later are not added by themselves, and there is still one mailbox per user.

## Capabilities

### New Capabilities

### Modified Capabilities
- `mail-inbox`: several folders per mailbox, chosen from the server's list; fetching and errors per folder.

## Impact

- Backend: `core.mail` (IMAP client, mailbox settings, fetch), new endpoint for the folder list, new table `core.mailbox_folders` with data migration.
- API: `folder` becomes `folders` in `/api/mail/mailbox`; only the own frontend uses it.
- Frontend: mailbox card in the inbox.
- Tests and e2e helpers that set up a mailbox, `e2e/COVERAGE.md`, `README.md`.
