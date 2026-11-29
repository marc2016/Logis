# Tasks

## 1. Backend

- [x] 1.1 Core migration for `living_area` and `allocation` with checks; long-term rental migration for `occupants` (design D1). Verify with migration tests: existing units, costs and tenancies unchanged, costs `NONE`.
- [x] 1.2 Living area in unit input and views with validation. Verify with `RealestateTest`/units tests: set, change, clear, 0 rejected.
- [x] 1.3 Allocation in cost input and views, the target rule and the suggestion endpoint (design D1, D2). Verify with `PropertyCostsTest` cases for each scenario of „Allocation of costs“.
- [x] 1.4 Occupants in tenancy input and views. Verify with `TenanciesTest` cases.

## 2. Frontend

- [x] 2.1 Living area in the unit dialog and on the property page. Verify with frontend tests.
- [x] 2.2 Allocation in the cost dialog (options by target, suggestion) and as a badge in the cost list (design D3). Verify with `UtilityBasis.test.tsx` cases.
- [x] 2.3 Occupants in the tenancy dialog and on the tenancy page. Verify with `TenancyPage.test.tsx`.

## 3. Verification

- [x] 3.1 Run backend and frontend tests, lint and build; run the end-to-end tests `properties`, `finances`, `tenancies` and `layout`. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the specs `properties`, `tenancies` and `property-finances`. Then `utility-statements`.
