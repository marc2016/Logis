# Tasks

## 1. Backend

- [x] 1.1 Suggest categories from earlier invoices and keywords (design D2, D3); a unit test covers same, similar and different descriptions, the newest choice, keyword order and a missing category
- [x] 1.2 Return `suggestedCategoryId` for open invoices and stop storing suggestions on import (design D1, D4); `ServiceInvoicesTest` covers a first invoice, a later invoice, an archived category and an invoice on a unit the user cannot edit

## 2. Frontend

- [x] 2.1 Fill in and mark suggestions and name the number of positions without category; `ServiceInvoices.test.tsx` covers suggestion, change and the hint
- [x] 2.2 Check the page at phone and desktop width by eye

## 3. End to end and documentation

- [x] 3.1 Extend `service-invoices.spec.ts` by the suggestion and update `e2e/COVERAGE.md`; the test passes
- [x] 3.2 Update the service invoices paragraph in `README.md`

## 4. Integration

- [x] 4.1 Backend tests, frontend tests, lint, build and `.github/scripts/check-openspec-issues.sh` pass

## Workflow follow-up

- Archive the change and open the pull request with `Closes #59`.
