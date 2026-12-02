# Tasks

## 1. Backend

- [x] 1.1 Migration widening the purpose check, FORGOT links, the endpoint and sending after commit (design D1, D2). Verify with `PasswordForgottenTest` for each scenario of „Forgotten password“, plus: invitation and admin reset link stay valid, invited users get no mail, by e-mail address, no mail server.

## 2. Frontend

- [ ] 2.1 Link and form on the sign-in page; `FORGOT` on the page „Passwort festlegen“ (design D3). Verify with `LoginPage.test.tsx` and `PasswordLink.test.tsx`.

## 3. End-to-end

- [ ] 3.1 `e2e/tests/password-forgotten.spec.ts`: request, mail, new password, sign-in with the code. Row in `e2e/COVERAGE.md`. Verify on desktop and phone.

## 4. Verification

- [ ] 4.1 Run backend and frontend tests, lint, build and the affected end-to-end tests. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the spec `authentication`.
