# Spec Delta

## ADDED Requirements

### Requirement: Open the original mail
Besides the mail text, a user SHALL be able to open a mail of their inbox with „Original öffnen“ in the mail view (see `file-viewing`), with its formatted body and its attachments, and to download it as `.eml`. Asking for the original of a deleted mail or of another user's mail MUST answer „Mail nicht gefunden“.

#### Scenario: Look at the original
- **WHEN** Anna taps „Original öffnen“ on a mail in her inbox
- **THEN** the mail view shows the mail with its attachments

#### Scenario: Deleted mail
- **WHEN** Anna opens the address of the original of a mail she deleted
- **THEN** the system answers „Mail nicht gefunden“

#### Scenario: Another user's mail
- **WHEN** Bert opens the address of the original of one of Anna's mails
- **THEN** the system answers „Mail nicht gefunden“
