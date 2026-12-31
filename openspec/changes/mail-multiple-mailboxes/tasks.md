# Tasks

## 1. Backend: several mailboxes

- [ ] 1.1 Add the migration (design D1, D9); a migration test shows existing mailboxes, folders with poll times, mails, removed mailboxes' mails, consents and export log rows survive
- [ ] 1.2 Move mailbox settings, fetch runs, poller and API to mailbox IDs (design D7, D8); tests cover two mailboxes of one user, one failing while the other is fetched, and the same mail in both
- [ ] 1.3 Deleting a mailbox keeps its mails for the owner and removes its shares; covered by a test

## 2. Backend: sharing

- [ ] 2.1 Register the shareable type `mailbox` with „Lesen“ and „Bearbeiten“ and a message per type (design D2); tests cover inviting, revoking and rejecting `OWNER`
- [ ] 2.2 Check every mail and mailbox endpoint against the role (design D3); tests cover owner, editor, viewer, stranger and admin for each endpoint
- [ ] 2.3 Unit assignment and record links in shared mailboxes (design D5, D6); tests cover missing rights of either person and mails in a mailbox that is not shared
- [ ] 2.4 Notifications to owner and editors (design D7); tests cover viewer, editor and owner
- [ ] 2.5 Admin export per mailbox (design D9); export tests adapted

## 3. Frontend

- [ ] 3.1 Mailbox list with settings, adding, removing and fetching per mailbox; component tests
- [ ] 3.2 „Freigaben“ dialog for mailboxes, and actions hidden for viewers; component tests
- [ ] 3.3 Inbox column and filter „Postfach“, dashboard tile and export page; component tests
- [ ] 3.4 Check the inbox at phone and desktop width by eye with the development data

## 4. End to end and documentation

- [ ] 4.1 Adapt the e2e mailbox helpers and add a test in which one user shares a second mailbox and another works with its mail; `e2e/COVERAGE.md` names it
- [ ] 4.2 Update the mailbox, privacy and mail export sections in `README.md`

## 5. Integration

- [ ] 5.1 Backend tests, frontend tests, lint, build and `.github/scripts/check-openspec-issues.sh` pass

## Workflow follow-up

- Archive the change and open the pull request with `Closes #66`.
