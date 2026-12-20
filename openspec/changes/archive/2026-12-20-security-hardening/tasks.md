# Tasks

## 1. Account protection

- [x] 1.1 Require the current password for new recovery codes (AccountTest, LoginFlowTest)
- [x] 1.2 Require the current password when confirming a new address; wrong password counts as attempt (EmailChangeTest)
- [x] 1.3 Password fields in „Mein Konto“ for recovery codes and address confirmation (AccountPage.test.tsx, e2e account and outgoing-mail)
- [x] 1.4 Passkey sign-in ignores a lockout (PasskeysTest)
- [x] 1.5 Lock the user row while checking the second factor (LoginFlowTest)
- [x] 1.6 nginx rate limit for password-checking account steps (nginx config, image smoke test)

## 2. Admin and shared data

- [x] 2.1 Admin may set an address only when none exists or the invitation is open; read-only field in the dialog (UserInvitationsTest, UsersPage.test.tsx)
- [x] 2.2 Mail to the user when an admin resets two-factor authentication (AdminUsersTest)
- [x] 2.3 Agency changes only for sole users and admins, `editable` in the list and a read-only dialog (AgenciesTest, Vermittler.test.tsx)
- [x] 2.4 IMAP: password needed when port or encryption change, internal hosts rejected (MailInboxTest)

## 3. Dependencies and deployment

- [x] 3.1 Tomcat 10.1.63, PostgreSQL driver 42.7.15, jsoup 1.24.1, PDFBox 3.0.8 (full backend test suite)
- [x] 3.2 `npm audit fix` in the frontend (`npm audit` reports 0, tests, lint, build)
- [x] 3.3 Secure session cookie with `LOGIS_SESSION_COOKIE_SECURE`, unprivileged nginx on 8080, no access log for `/api/ical/`, `.github/dependabot.yml` (image smoke test, CI e2e)

## Workflow follow-up

- Archive the change and sync the specs.
