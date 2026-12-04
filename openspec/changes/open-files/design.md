# Design

## Context

- `GET /api/documents/{id}` sends only JPEG/PNG/WebP inline; everything else, PDFs included, goes out as `attachment`. `DocumentList` and the utility statement page link with `download`.
- Upload types are checked by signature in `core.documents.FileType` (PDF, JPEG, PNG, WebP, HEIC). Server-stored documents (`Documents.store`) already allow `message/rfc822` and `text/plain`; the booking import stores every imported mail as `<name>.eml`.
- Stored inbox mails keep their raw bytes until deleted (`StoredMail.forget()` clears them, and deleted mails leave the list). `MailContent` parses text (jsoup), `MailAttachments` collects attachments, including those inside forwarded `message/rfc822` parts.
- `core.documents` and `core.mail` do not depend on each other today.
- nginx sets for all responses: CSP `default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; … frame-ancestors 'none'`, `X-Frame-Options: DENY`, `nosniff`. The dev server sets none of these.

## Goals / Non-Goals

**Goals:**
- One mail view (backend parse + frontend component) for inbox mails and mail documents.
- Safe rendering of untrusted HTML that does not rely on nginx alone.

**Non-Goals:**
- An in-app PDF viewer (pdf.js). PDFs use the browser's viewer.
- Previews for HEIC or Office files; replying to or forwarding mails; saving a mail attachment as a document.
- Showing external images on request.

## Decisions

### D1: PDFs inline via the existing endpoint
`?inline=true` also sends `application/pdf` inline. The frontend opens PDFs with `target="_blank" rel="noopener"` on the inline address and keeps a separate download action. The session cookie goes along, so no token in the URL is needed.
*Alternative:* pdf.js in a dialog. Rejected (bundle size, more code); the user chose the native viewer.

### D2: Mail parsing lives in `core.mail` as public API
A new `MailView` record with `parse(byte[] raw)` in `core.mail` returns `from`, `to`, `cc`, `date`, `subject`, `html` (sanitized, or null), `text`, `forwarded` (a mail forwarded as attachment, shown below the body, since imported booking mails often arrive that way) and `attachments` (index, file name, size, content type). Images an HTML body embeds by `cid:` are not listed as attachments. It also offers `attachment(raw, index)`. `core.documents` uses it for mail documents. Dependency direction is documents → mail; mail does not need documents.
*Alternative:* parsing in the frontend (e.g. postal-mime). Rejected: the server already parses with Jakarta Mail and jsoup, and attachments stay behind the rights check without shipping the whole raw mail.

### D3: Shared file signature detection
`FileType` moves from `core.documents` into a small neutral package (`app.logis.core.files`, public, no dependencies) and gains `isMail(byte[])`. Documents use it for uploads, the mail view for the content type of attachments. An attachment's content type comes from its signature, never from the mail's declared type, so only real PDFs and images are sent inline.

### D4: EML detection for uploads
A file is a mail when its first header block (up to the first empty line, at most 64 KB) consists only of syntactically valid header lines (`Name: value` or folded continuation lines), and contains a `From` header. Uploaded mails are stored as `message/rfc822`. The file name is kept; no extension check, so `.eml` from any mail program works. The rejection message changes to „Nur PDF-, Bild- oder E-Mail-Dateien bis 10 MB“ (backend constant and `DOCUMENT_RULE`). `DOCUMENT_ACCEPT` gains `message/rfc822,.eml`.

### D5: Sanitize on the server, isolate in the browser
Two layers:
1. **Server:** jsoup `Safelist.relaxed()`, extended with `style` attributes and table layout attributes (booking mails depend on them). `img src` is kept only for `cid:` references, which are replaced by `data:` URIs of the embedded image (JPEG/PNG/GIF/WebP by signature, up to 2 MB per mail in total); every other `src` is removed. `<a>` gets `target="_blank" rel="noopener noreferrer"`. CSS declarations that load something (`url()`, `image-set()`, `expression()`, `@import`) are removed from `style` attributes; `<style>` blocks are dropped (most mails, booking mails included, style inline).
2. **Browser:** the HTML goes into `<iframe sandbox="allow-popups allow-popups-to-escape-sandbox" srcdoc=…>`: no scripts, no forms, opaque origin. `srcdoc` is used instead of a URL because nginx forbids framing (`frame-ancestors 'none'`); a `srcdoc` document inherits the page's CSP, so `img-src 'self' data:` blocks remote images in production as a third guard. Without `allow-same-origin` the parent cannot measure the frame's content, so the frame gets a fixed height (55 % of the screen) with its own scrolling.

*Alternative:* text only. Rejected by the user: booking mails lose their layout.

### D6: Endpoints
- Documents (rights as for download; non-mail documents answer 404 „Dokument nicht gefunden“):
  - `GET /api/documents/{id}/mail` returns the mail view JSON.
  - `GET /api/documents/{id}/mail/attachments/{index}?inline=` returns the attachment.
- Inbox (own mails only, else 404 „Mail nicht gefunden“; a forgotten mail has empty raw bytes and also answers 404):
  - `GET /api/mail/inbox/{id}/original` returns the mail view JSON.
  - `GET /api/mail/inbox/{id}/original/attachments/{index}?inline=`
  - `GET /api/mail/inbox/{id}/original.eml` (download, `message/rfc822`).
- An unreadable mail answers 200 with `readable: false`, so the view can show „Die E-Mail konnte nicht gelesen werden.“ next to the download.

The attachment index is its position in the order `MailAttachments.of` returns, so it stays stable for the same raw bytes.

### D7: Frontend
- A `MailView` component (`components/mail/`) takes the view address and the address prefix for attachments, and renders header fields, the body frame and the attachment list (PDF/images: link to the inline address in a new tab; others: `download` link).
- On phones it is shown in a full-height `Dialog`, like the existing image preview.
- `DocumentList`: by content type, an entry opens the image preview (as today), a PDF in a new tab, or a mail in the `MailView` dialog; the download button stays for all.
- Utility statement page: the PDF link opens inline in a new tab.
- `InboxDialog`: a button „Original öffnen“ opens the same dialog; a link „Als .eml herunterladen“ sits inside it.

## Risks / Trade-offs

- [Android Chrome has no built-in PDF viewer and downloads inline PDFs or hands them to an app] → Acceptable: it behaves as today there. The download action stays.
- [A PDF can contain JavaScript and is served from the app's origin] → Browser PDF viewers run PDF scripts in their own sandbox without access to the page origin; `nosniff` and the signature check make sure only real PDFs are served as `application/pdf`.
- [Sanitizer gaps (CSS tricks, unusual markup)] → Isolation by the sandboxed frame without scripts and an opaque origin, plus the CSP. Tests feed known XSS vectors through `MailView.parse`.
- [No CSP in dev] → The server sanitizer removes remote sources itself, so dev shows the same result.
- [Large mails] → Inbox raw mails and documents are capped (documents 10 MB upload, 25 MB server-stored); parsing happens per request without caching, which is fine for single-user viewing.

## Migration Plan

No schema or data migration: existing `message/rfc822` documents become viewable as they are. Rollback means redeploying the previous version; uploaded `.eml` documents then simply download again.
