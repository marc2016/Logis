## MODIFIED Requirements

### Requirement: Send system mails
Parts of Logis SHALL be able to send plain-text mails to one or more addresses, optionally with copies and file attachments, through the configured server, with the configured sender. If no server is configured, sending MUST fail without trying. The caller MUST learn whether sending succeeded. Failures MUST be logged without the mail's text and attachments.

#### Scenario: No server configured
- **WHEN** no outgoing mail server is configured and a part of Logis sends a mail
- **THEN** no connection is attempted, and the caller learns that sending is not set up

#### Scenario: Server down
- **WHEN** the configured server is unreachable while a part of Logis sends a mail
- **THEN** the caller learns that sending failed, and the log names the recipient's domain but not the text

#### Scenario: Mail with attachment
- **WHEN** a part of Logis sends a mail to two addresses with a copy and a PDF attached
- **THEN** both addresses and the copy receive the same mail with the PDF
