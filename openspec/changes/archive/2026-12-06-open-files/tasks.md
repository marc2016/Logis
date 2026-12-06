# Tasks

## 1. Shared file type detection

- [x] 1.1 Move `FileType` from `core.documents` to a public `app.logis.core.files` package (design D3), keep `DocumentService` on it, and verify `ModularityTest`/`ApplicationModules.verify()` and `DocumentsTest` still pass
- [x] 1.2 Add `FileType.isMail(byte[])` per design D4 (valid header block with `From`, Jakarta Mail parses it) with unit tests for a real-structured invented mail, a renamed Word/ZIP file, plain text without headers and a header block without `From`

## 2. PDFs open inline

- [x] 2.1 Send `application/pdf` inline on `GET /api/documents/{id}?inline=true` and verify in `DocumentsTest` that PDFs come inline with `nosniff`, other types (HEIC, `message/rfc822`) still as attachment, and a user without rights gets 404 „Dokument nicht gefunden“
- [x] 2.2 In `DocumentList`, open PDFs on tap in a new tab (`target="_blank" rel="noopener"`, inline address) and keep the download action; verify with a frontend test in `TenancyDocuments.test.tsx` or `Realestate.test.tsx`
- [x] 2.3 On the utility statement page, let the PDF link open inline in a new tab instead of `download`; verify in `UtilityStatements.test.tsx`

## 3. Mail view parsing (backend)

- [x] 3.1 Add public `MailView` in `core.mail` (`parse(raw)` → from, to, cc, date, subject, readable, html, text, attachments with index, name, size, content type by signature; `attachment(raw, index)`), reusing `MailAttachments` ordering; unit tests with invented mails cover plain text, HTML, forwarded mail attachments and an unreadable file (`readable: false`)
- [x] 3.2 Sanitize the HTML per design D5 (relaxed safelist plus `style` and table attributes, `cid:` images as `data:` URIs up to 2 MB, remote `src` and CSS `url()` removed, links with `target="_blank" rel="noopener noreferrer"`); verify with tests feeding script tags, event handlers, `javascript:` links, forms, remote images and CSS `url()` through `MailView.parse`

## 4. Mail documents

- [x] 4.1 Accept mail uploads in `DocumentService` (stored as `message/rfc822`, 10 MB) and change the rejection message to „Nur PDF-, Bild- oder E-Mail-Dateien bis 10 MB“; verify in `DocumentsTest` and `BookingDocumentsTest` (mail accepted, Word file and 12 MB PDF rejected with the new message)
- [x] 4.2 Add `GET /api/documents/{id}/mail` and `GET /api/documents/{id}/mail/attachments/{index}?inline=` (design D6: rights as for download, non-mail documents and unknown indexes answer 404, only PDF/JPEG/PNG/WebP inline); verify in `DocumentsTest` incl. a booking mail and a `VIEWER` getting 404
- [x] 4.3 Update `DOCUMENT_ACCEPT` and `DOCUMENT_RULE` in `frontend/src/components/documents.ts` and verify the upload tests that check the rule text

## 5. Inbox original (backend)

- [x] 5.1 Add `GET /api/mail/inbox/{id}/original`, `/original/attachments/{index}?inline=` and `/original.eml` (design D6); verify in `MailInboxTest` that the owner gets view, attachment and `.eml`, and that another user and a deleted (forgotten) mail get 404 „Mail nicht gefunden“

## 6. Mail view (frontend)

- [x] 6.1 Build the shared `MailView` component and dialog (design D7: header fields, sandboxed `srcdoc` iframe with `sandbox="allow-popups allow-popups-to-escape-sandbox"`, text fallback, attachment list with inline links for PDF/images and download for others, „Die E-Mail konnte nicht gelesen werden.“ with download when unreadable); verify with a vitest test of the rendering, the sandbox attribute and the attachment links
- [x] 6.2 Open mail documents in the `MailView` dialog from `DocumentList`; verify with a frontend test on booking documents
- [x] 6.3 Add „Original öffnen“ to `InboxDialog` with the `MailView` dialog and „Als .eml herunterladen“; verify in `Mail.test.tsx`
- [x] 6.4 Check the mail view dialog at phone and tablet widths with the layout check in `e2e/tests/layout.spec.ts`

## 7. End to end

- [x] 7.1 Add `e2e/tests/file-viewing.spec.ts` with invented data: open a PDF document in a new tab, upload an `.eml` to a tenancy and read it in the mail view with an embedded image and a PDF attachment, open the original of an inbox mail; verify the suite passes on desktop and phone
- [x] 7.2 Add a `file-viewing` row to `e2e/COVERAGE.md` and extend the `bookings` and `mail-inbox` rows; verify every named test file exists
- [x] 7.3 Run `cd backend && ./mvnw test`, `cd frontend && npm test && npm run lint && npm run build`, and verify that no real mail values are left in the new test files

## Workflow follow-up

- Archive the change with `/opsx:archive` after review.
