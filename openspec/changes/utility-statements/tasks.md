# Tasks

## 1. Backend

- [x] 1.1 `AllocableCosts` in `core/realestate` as a named interface (design D1). Verify with a test: only allocable costs in the period, with unit and allocation.
- [x] 1.2 Migration for statements, frozen costs and results with the overlap constraint (design D2). Verify: the backend starts; overlapping periods rejected.
- [x] 1.3 `UtilityCalculation` (design D3). Verify with a unit test per scenario of „Distribution of costs“ and „Result per tenancy“, plus vacancy, rounding remainder and missing data.
- [x] 1.4 Statement service and endpoints: start, read draft, settle, cancel, list; access by property and unit. Verify with `UtilityStatementsTest` for each scenario of „Draft“, „Settle and cancel“ and „Access“.
- [x] 1.5 One-off entries in `RentLedger` and the rent account (design D4). Verify with `RentLedgerTest` and `RentPaymentsTest` cases for both scenarios of „Utility statement in the rent account“.
- [x] 1.6 `UtilityStatementPdf` and storing it per tenancy (design D5). Verify with a test that reads the PDF text back: names, period, costs, shares, result.

## 2. Frontend

- [x] 2.1 List and statement page with draft, missing data, results, settle and cancel (design D6). Verify with frontend tests including a viewer of one unit.
- [x] 2.2 Rent account entries with their label. Verify with `RentAccount.test.tsx`.

## 3. End-to-end

- [x] 3.1 `e2e/tests/utility-statements.spec.ts`: two flats with areas and tenancies, costs with keys, draft with a missing occupant fixed, settle, PDF in the tenancy's documents, entry in the rent account. Row in `e2e/COVERAGE.md`. Add the statement page to `layout.spec.ts`. Verify on desktop and phone.

## 4. Verification

- [ ] 4.1 Run backend and frontend tests, lint, build and the full end-to-end suite. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the specs `utility-statements` and `rent-payments`.
