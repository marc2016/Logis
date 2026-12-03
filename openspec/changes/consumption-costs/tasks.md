# Tasks

## 1. Backend

- [ ] 1.1 Migration and cost fields with validation and suggestion (design D1). Verify with `PropertyCostsTest` for „Heating by consumption“ and a migration test.
- [ ] 1.2 `ConsumptionReader` and `UtilityCalculation` with consumption keys, missing data and hints (design D2, D3). Verify with unit tests for each scenario of „Costs by consumption“.
- [ ] 1.3 Service, frozen lines and PDF (design D3, D4). Verify with `UtilityStatementsTest` cases: draft with consumption, settle freezes, PDF names the key.

## 2. Frontend

- [ ] 2.1 Cost dialog fields, labels, hints on the statement page (design D4). Verify with `UtilityBasis.test.tsx` and `UtilityStatements.test.tsx`.

## 3. End-to-end

- [ ] 3.1 Extend `utility-statements.spec.ts` with a hot water cost by consumption and meter readings. Verify on desktop and phone.

## 4. Verification

- [ ] 4.1 Run backend and frontend tests, lint, build and the affected end-to-end tests. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the specs `property-finances` and `utility-statements`.
