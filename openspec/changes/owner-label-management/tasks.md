# Tasks

## 1. Backend

- [x] 1.1 List, rename, merge and delete endpoints with access checks (design D1, D2). Verify with `OwnerLabelManagementTest` for each scenario of „Manage owner-use labels“, incl. a label of another unit and the viewer.

## 2. Frontend

- [x] 2.1 Page „Labels“ with navigation entry, rename and merge dialogs and delete with confirmation (design D3). Verify with `Labels.test.tsx`: list, rename, rename onto an existing name shows the message, merge, delete, viewer without actions.

## 3. End-to-end

- [ ] 3.1 `e2e/tests/owner-labels.spec.ts`: two spellings, rename, merge, the calendar bar shows the merged label. Row in `e2e/COVERAGE.md`; the page in `layout.spec.ts`. Verify on desktop and phone.

## 4. Verification

- [ ] 4.1 Run backend and frontend tests, lint, build and the affected end-to-end tests. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the spec `bookings`.
