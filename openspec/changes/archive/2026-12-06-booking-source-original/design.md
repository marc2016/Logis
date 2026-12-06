# Design

## Context

- `vacationrental.booking_sources.document_id` (NOT NULL, unique) already links every source to its `.eml` document in `core.documents`; deleting the document deletes the source.
- The booking API returns `sources` as `SourceRef(id, kind, label, receivedAt)` only to users with at least `EDITOR`; below that the list is empty.
- Change `open-files` added `GET /api/documents/{id}/mail` and `/mail/attachments/{index}` with the same rights as a document download, and the frontend `MailViewDialog` (url, attachmentsUrl, downloadUrl, fallbackTitle).

## Goals / Non-Goals

**Goals:** open the original of the selected source with existing endpoints and the existing dialog.

**Non-Goals:** highlighting field locations inside the original mail; originals for future non-mail source kinds (`PDF`), which get their own viewer when they exist.

## Decisions

**D1 – Expose `documentId` on `SourceRef`.** The page already gets the source list; adding the document id lets it call the document mail endpoints directly. *Alternative:* a new `GET /api/vacationrental/bookings/{id}/sources/{sourceId}/original` proxy. Rejected: duplicates the parsing, attachment and rights logic of the document endpoints for no gain, since the rights are the same (sources and documents are both `EDITOR`-only on the unit).

**D2 – Button only for `kind = MAIL`.** The button is placed in the header of the source article in `SourcePanel`, next to the label, and opens `MailViewDialog` with `/api/documents/{documentId}/mail`, `/mail/attachments` and `/api/documents/{documentId}` as download; `fallbackTitle` is the source label. The selected source and the field highlight are kept while the dialog is open.

## Risks / Trade-offs

- [Response grows by one field] → Additive JSON change; the frontend type gets a required `documentId: number`, since every source has one.
- [Document deleted while the page is open] → The mail endpoint answers 404 and the dialog shows its error state; reloading drops the source (existing behavior).

## Migration Plan

No schema or data change. Deploy backend and frontend together; rollback by reverting the commit.
