# Proposal

## Why

The „Quelle“ tab of a booking shows only the text the recognition read from a mail. To see the mail itself (layout, images, attachments such as the provider's PDF confirmation) a user has to find the matching `.eml` in the booking's document list. The mail view from change `open-files` can already show stored mails, so the source should open its original directly.

## What Changes

- The source panel of a booking gets a button „Original öffnen“ for the selected source. It opens the mail document the source belongs to in the existing mail view dialog (body, attachments, „Als .eml herunterladen“).
- The booking's source references carry the id of that document, so the page can open it. No new endpoint and no migration: the source table already stores the document id, and the document mail endpoints already check the rights.

## Capabilities

### New Capabilities

_None._

### Modified Capabilities

- `booking-sources`: a new requirement „Original of a source“: a source can be opened as the original mail, with the same rights as the booking's documents.

## Impact

- Backend: `BookingSources.SourceRef` (and its mapping in `BookingSources.view`) gains `documentId`; booking API response changes additively.
- Frontend: `SourceRef` type in `modules/vacationrental/api`, `SourcePanel.tsx` opens `MailViewDialog` with `/api/documents/{documentId}/mail…`.
- Tests: backend booking source test, frontend `BookingPage.test.tsx`, e2e booking/file-viewing test and `e2e/COVERAGE.md`.
