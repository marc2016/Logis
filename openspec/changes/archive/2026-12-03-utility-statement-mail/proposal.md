# Proposal

## Why

A settled utility statement creates a PDF per tenancy (change utility-statements), but the owner still has to download it and mail it to the tenants by hand.

## What Changes

- On a settled statement, „An Mieter senden“ per tenancy and „Alle senden“: a mail with the PDF attached goes to every tenant of the tenancy with an e-mail address, with a copy to the sender's own address.
- The mail names the period and the result (additional payment or credit) and refers to the PDF.
- The statement page shows per tenancy when and to whom it was sent, and tenants without an address; sending again is possible.
- System mails can carry several recipients, a copy and attachments.

Not part of this change: sending automatically on settling, a mail template to edit, sending other documents.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `utility-statements`: sending the statement to the tenants.
- `outgoing-mail`: system mails with several recipients, a copy and attachments.

## Impact

- Backend: `MailSender` gets a richer send (core mail); a core API for the user's own address; longtermrental: send endpoint, sent time and recipients per result (migration).
- Frontend: buttons and sent state on the statement page.
- End-to-end: settle, send to all, the mail with PDF arrives at the test mail server.
