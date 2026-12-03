# Tasks

## 1. Backend

- [x] 1.1 `ServiceInvoiceReader` for the position table (design D1). Verify with a unit test on an invented PDF built in the test: positions across a page break, stay periods, totals, sum check.
- [x] 1.2 Migration and import in the mail handler with provider and unit (design D1, D2). Verify with a mail import test: recognised, duplicate ignored, inbox result, first invoice asks for the unit.
- [x] 1.3 Matching, review endpoints, confirm with costs and receipts, discard and reopen, `PropertyCosts` in core (design D3, D4). Verify with `ServiceInvoicesTest` for each scenario of „Stays and bookings“ and „Confirm an invoice“, incl. access.
- [x] 1.4 Booking view with its costs. Verify in `ServiceInvoicesTest`.

## 2. Frontend

- [x] 2.1 Page „Rechnungen“ with list and review, booking costs on the booking page, inbox label (design D5). Verify with `ServiceInvoices.test.tsx`.

## 3. End-to-end

- [ ] 3.1 `e2e/tests/service-invoices.spec.ts`: an invented invoice mail with PDF through the test mail server, choose the unit and categories, confirm, costs in the finances and on the booking. Row in `e2e/COVERAGE.md`. Verify on desktop and phone.

## 4. Verification

- [ ] 4.1 Run backend and frontend tests, lint, build and the full end-to-end suite. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the spec `service-invoices`.
