# Tasks

## 1. Backend

- [x] 1.1 Add `documentId` to `BookingSources.SourceRef` and its mapping in `BookingSources.view` (design D1); verify in `MailSourcesTest` that `GET` of an imported booking returns `sources[0].documentId` equal to the source's `document_id`, and that `GET /api/documents/{documentId}/mail` returns the mail's subject for an `EDITOR` and HTTP 404 for a `VIEWER`

## 2. Frontend

- [x] 2.1 Add `documentId: number` to the `SourceRef` type in `modules/vacationrental/api` and update test fixtures that build sources; verify `npm run lint` and `npm run build` pass
- [x] 2.2 Add „Original öffnen“ to the source header in `SourcePanel.tsx` for `kind = MAIL`, opening `MailViewDialog` with the document mail URLs and the source label as fallback title (design D2); verify with tests in `BookingPage.test.tsx`: the button opens the mail view of the selected source (with two sources, the selected one), the download link points to `/api/documents/{documentId}`, and closing keeps the source selected

## 3. End-to-end

- [x] 3.1 Extend `e2e/tests/mail-import.spec.ts` after the highlighted passage: click „Original öffnen“ and check the mail view shows the imported mail's subject, then close it; verify the test passes on desktop and phone
- [x] 3.2 Add the new journey to the `booking-sources` row of `e2e/COVERAGE.md` (`mail-import.spec.ts` original of a source, `BookingPage.test.tsx`, `MailSourcesTest`); verify every named test file exists

## Workflow follow-up

- Archive the change with `/opsx:archive` and sync the `booking-sources` spec.
