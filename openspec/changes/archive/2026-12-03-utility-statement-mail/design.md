# Design

## Context

See proposal.md. `MailSender.send(to, subject, text)` sends one plain-text mail through `SmtpClient`. Utility statement results store the PDF's `document_id`. Tenants have an optional `email`. Modules reach core users only through named interfaces; none exposes a user's address yet.

## Decisions

### D1: Richer system mails

`MailSender` gets `send(Message)` with `record Message(List<String> to, List<String> cc, String subject, String text, List<Attachment> attachments)` and `record Attachment(String fileName, String contentType, byte[] content)`; the old method delegates to it. `SmtpClient.Mail` carries the lists; `JakartaSmtpClient` uses a multipart message when there are attachments.

### D2: Own address

`UserContacts` (type-level named interface in `core/users`) answers `email(userId)` for the acting user only, so modules can put the sender in copy.

### D3: Sending

`POST /api/longtermrental/utility-statements/{id}/send` with `{tenancyIds}` (empty: all visible results). Requires `EDITOR` on the property and a settled statement. Per result: addresses of the tenancy's tenants (data not deleted), the PDF from `Documents.contents`, the mail „Nebenkostenabrechnung <Zeitraum>“; one mail per tenancy, so tenants of different flats never see each other's addresses. `utility_statement_results` gets `sent_at` and `sent_to` (comma-separated addresses), set after a successful send. A failed send of one tenancy is reported per tenancy and does not stop the others. The response is the statement plus a list of problems per tenancy („keine E-Mail-Adresse“, „Versand fehlgeschlagen“).

### D4: Frontend

On a settled statement: „Alle senden“ in the header (confirmation), and per result row „An Mieter senden“ or „Erneut senden“ with the sent date and addresses as hint; problems are listed after sending.

## Risks / Trade-offs

- [Wrong tenant address] → the result row shows the addresses before sending (from the tenancy), and the confirmation names how many mails go out.

## Migration Plan

Two nullable columns on `longtermrental.utility_statement_results`; existing results count as not sent.
