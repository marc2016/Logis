# Tasks

## 1. Backend

- [x] 1.1 Migration for `core.password_links` (design D1). Verify with a migration test: existing users unchanged.
- [x] 1.2 Invite, resend and reset by link with mail (design D2, D4). Verify with `UserInvitationsTest`: each scenario of „Create users“ and „Reset password …“ incl. no mail server and the rollback.
- [x] 1.3 Public endpoints to read and use a link (design D3). Verify with tests for each scenario of „Choose a password through a link“, incl. disabled user and newest link only. Adapt existing tests that create users with a password.

## 2. Frontend

- [x] 2.1 User management: invite dialog, „Einladung offen“, resend, reset as confirmation (design D5). Verify with `UsersPage.test.tsx`.
- [x] 2.2 Page „Passwort festlegen“ (design D5). Verify with a frontend test: valid link, mismatching passwords, expired link.

## 3. End-to-end

- [x] 3.1 `e2e/tests/invitation.spec.ts`: admin invites, the mail arrives at the test mail server, the link sets the password, sign-in with two-factor setup. Adapt `admin.spec.ts` and helpers that create users. Row in `e2e/COVERAGE.md`. Verify on desktop and phone.

## 4. Verification

- [x] 4.1 Run backend and frontend tests, lint, build and the full end-to-end suite. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the specs `user-management` and `authentication`.
