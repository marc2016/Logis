# Tasks

## 1. Backend

- [x] 1.1 Migration for meters and readings (design D1). Verify with a migration test that existing data is untouched.
- [x] 1.2 Service, endpoints, reading photos and the public `Meters` API (design D2, D3). Verify with `MetersTest` for each scenario of „Meters“, „Readings“ and „Access to meters“, plus deleting the property.

## 2. Frontend

- [x] 2.1 Section „Zähler“ with meter and reading dialogs, history and photo (design D4). Verify with `Meters.test.tsx`, incl. a viewer of one unit.

## 3. End-to-end

- [x] 3.1 `e2e/tests/meters.spec.ts`: meter on a flat, two readings with consumption, a lower value rejected. Row in `e2e/COVERAGE.md`; the property page with meters in `layout.spec.ts`. Verify on desktop and phone.

## 4. Verification

- [x] 4.1 Run backend and frontend tests, lint, build and the affected end-to-end tests. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the spec `meters`. Part 2: `consumption-costs`.
