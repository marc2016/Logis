# Tasks

## 1. Backend

- [ ] 1.1 Add the migration for `core.mailbox_folders` with data copy and map the folders on the mailbox (design D1); a migration test shows an existing mailbox keeps folder and last poll time
- [ ] 1.2 Add the folder list to the IMAP client and `POST /api/mail/mailbox/folders` (design D3); tests against GreenMail cover nested folders, wrong password, internal host and changed host without password
- [ ] 1.3 Save `folders` instead of `folder`, with validation and connection test (design D5), and adapt existing tests; `MailInboxTest` covers no folder, several folders and a folder that is gone
- [ ] 1.4 Fetch all chosen folders with a start date per folder and errors per folder (design D2, D4); tests cover a folder added later, a mail in two folders, a renamed folder and the total of the progress

## 2. Frontend

- [ ] 2.1 Replace the text field with „Ordner laden“ and the checkbox tree (design D6); `Mail.test.tsx` covers loading, ticking, saving, load errors and a folder that is gone
- [ ] 2.2 Check the settings at phone and desktop width by eye with the development data

## 3. End to end and documentation

- [ ] 3.1 Adapt the e2e mailbox helpers and add a test that ticks a subfolder and fetches a mail from it; the test passes and `e2e/COVERAGE.md` names it
- [ ] 3.2 Update the mailbox section in `README.md`; it describes the folder choice as built

## 4. Integration

- [ ] 4.1 Backend tests, frontend tests, lint, build and `.github/scripts/check-openspec-issues.sh` pass

## Workflow follow-up

- Archive the change and open the pull request with `Closes #57`.
