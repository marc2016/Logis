# Tasks

## 1. Backend

- [x] 1.1 Category column, categories per owner type, upload and change of the category, server documents with category, inline images (design D1, D2). Verify with `DocumentCategoriesTest` and a migration test: existing documents unchanged, utility statement PDFs categorized.
- [x] 1.2 Unit documents (design D3). Verify with tests for each scenario of „Documents of a unit“ and deleting a property with documents.

## 2. Frontend

- [ ] 2.1 `DocumentList` with thumbnails, viewer, category groups, upload category and change (design D1, D2). Verify with `DocumentList.test.tsx`.
- [ ] 2.2 Tenancy page with categories; property page section „Dokumente“ with unit select (design D3). Verify with `TenancyPage.test.tsx` and `Realestate.test.tsx`.

## 3. End-to-end

- [ ] 3.1 Extend `tenancies.spec.ts` (contract as „Mietvertrag“, photo preview) and `properties.spec.ts` (document of a unit); the property page in `layout.spec.ts`. Rows in `e2e/COVERAGE.md`. Verify on desktop and phone.

## 4. Verification

- [ ] 4.1 Run backend and frontend tests, lint, build and the affected end-to-end tests. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the specs `tenancies` and `properties`.
