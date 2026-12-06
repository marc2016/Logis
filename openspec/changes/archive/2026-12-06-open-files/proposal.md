# Proposal

## Why

Files in Logis can only be downloaded, except image previews. On the phone that means a PDF lands in the downloads folder, and a mail (`.eml`, e.g. the booking mails the import stores on a booking) cannot be read at all without a mail program. Users want to look at a file right where it is listed.

## What Changes

- PDF documents (uploaded ones and generated ones such as the utility statement PDFs) open in a new browser tab in the browser's own viewer instead of being downloaded. Downloading stays possible.
- A new mail view shows a stored mail: sender, recipients, date, subject, the body (HTML formatted but without scripts and external content, otherwise plain text) and its attachments. PDF and image attachments open in a new tab; other attachments download.
- Mail documents (`.eml`) open in the mail view. This covers mails the import stored on bookings and mails a user uploads.
- Users may upload mails (`.eml`) as documents to every document owner, up to 10 MB. The rejection message becomes „Nur PDF-, Bild- oder E-Mail-Dateien bis 10 MB“.
- In the inbox, a mail can be opened in the mail view („Original öffnen“). A deleted mail is no longer listed; asking for its original by address answers „Mail nicht gefunden“.

## Capabilities

### New Capabilities
- `file-viewing`: opening stored files in the app: PDFs inline, mails in the mail view with a safe body and their attachments, and mails as an allowed document type.

### Modified Capabilities
- `bookings`: „Booking documents“ lists the accepted file types and the rejection message; both change to include mails.
- `mail-inbox`: the inbox gains opening the original mail.

## Impact

- Backend: `core.documents` (inline PDFs, EML upload detection, mail view of a document), `core.mail` (parsing a mail into a view with a safe HTML body and attachments, inbox endpoints for the original). File signature detection moves to a place both modules can use.
- Frontend: `DocumentList` (open PDFs and mails), utility statement page (PDF link opens instead of downloading), inbox dialog („Original öffnen“), a new shared mail view component.
- No schema change: documents already store any content type; imported mails already exist as `message/rfc822` documents.
- Security: the mail HTML is rendered in a sandboxed frame under the app's existing CSP; PDFs are served inline from the same origin with `nosniff`.
- E2E: a new journey test and an entry in `e2e/COVERAGE.md`.
