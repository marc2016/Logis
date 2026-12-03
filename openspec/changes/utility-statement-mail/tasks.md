# Tasks

## 1. Backend

- [x] 1.1 `MailSender.send(Message)` with recipients, copy and attachments (design D1). Verify with `SmtpMailSenderTest` against GreenMail: two recipients, copy, PDF attachment.
- [x] 1.2 `UserContacts` and the send endpoint with migration for sent time and addresses (design D2, D3). Verify with `UtilityStatementMailTest` for each scenario of „Send the statement to the tenants“, incl. no mail server, viewer forbidden and draft rejected.

## 2. Frontend

- [ ] 2.1 „Alle senden“, per row send and sent state, problems after sending (design D4). Verify with `UtilityStatements.test.tsx`.

## 3. End-to-end

- [ ] 3.1 Extend `utility-statements.spec.ts`: after settling, „Alle senden“; the tenant's mail with the PDF arrives at the test mail server. Verify on desktop and phone.

## 4. Verification

- [ ] 4.1 Run backend and frontend tests, lint, build and the affected end-to-end tests. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the specs `utility-statements` and `outgoing-mail`.
