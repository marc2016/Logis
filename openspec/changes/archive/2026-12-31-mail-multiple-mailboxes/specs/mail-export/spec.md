## MODIFIED Requirements

### Requirement: Consent to the admin export
The mailbox settings SHALL offer the switch „Admins dürfen meine Mails pseudonymisiert exportieren“, off by default and for existing mailboxes. It SHALL apply to one mailbox only. Only the user who set up the mailbox SHALL be able to change it, not the users it is shared with. While it is off, no admin MUST be able to see the mailbox in the export or export any of its mails. Switching it off MUST take effect for every export started afterwards.

#### Scenario: No consent
- **WHEN** Anna has not switched on the consent and an admin opens „Mail-Export“
- **THEN** Anna's mailbox is not offered, and an export request for it is answered with HTTP 404

#### Scenario: Give and revoke consent
- **WHEN** Anna switches the consent on, the admin exports, and Anna switches it off again
- **THEN** the first export contains Anna's mails, and a later export request for Anna's mailbox is answered with HTTP 404

#### Scenario: Only the owner decides
- **WHEN** an admin tries to switch on the consent for Anna's mailbox
- **THEN** the system rejects it, and the consent stays off

#### Scenario: Consent for one of two mailboxes
- **WHEN** Anna switches the consent on for „Vermittler“ but not for „Rechnungen“
- **THEN** the admin is offered „Vermittler“ only

### Requirement: Export index
The file `index.csv` SHALL list one row per exported mail with the file name, the received date, the pseudonymized sender and subject, the result, the kind, the agency, the mailbox owner's username and the mailbox name. Result and kind SHALL be the German labels the inbox shows, such as „Buchung angelegt“ and „Bestätigung“. A code without a label SHALL appear as it is.

#### Scenario: Index row
- **WHEN** Anna's unrecognised Fewo & Meer mail from 2026-11-03 is exported
- **THEN** `index.csv` has a row with its file name, 2026-11-03, the result „Nicht erkannt“, the agency „Fewo & Meer“, Anna's username and the mailbox name

#### Scenario: Vacation rental labels
- **WHEN** a booking confirmation that created a booking is exported
- **THEN** its row shows the result „Buchung angelegt“ and the kind „Bestätigung“

### Requirement: Export log
Every export SHALL be recorded per mailbox with the admin, the time, the number of mails and the filters. The page „Mail-Export“ SHALL list the recorded exports, newest first. The mailbox owner SHALL see their last export in the mailbox settings, with date, number of mails and admin. The log MUST NOT contain mail content.

#### Scenario: Owner sees the export
- **WHEN** the admin exported 42 of Anna's mails
- **THEN** Anna's mailbox settings show the last export with today's date, 42 mails and the admin's name

#### Scenario: Admin sees the log
- **WHEN** the admin opens „Mail-Export“ after two exports
- **THEN** both are listed with owner, mailbox, number of mails and filters, the newest first
