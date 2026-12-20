## MODIFIED Requirements

### Requirement: Configure a mailbox
A user SHALL be able to configure one IMAP mailbox with host, port, username, password, folder, a cut-off date and an on/off switch. The password MUST be stored encrypted and MUST never be returned by the system. When saving without a password, the stored password MUST only be used if host, username, port and encryption are unchanged; otherwise the system MUST ask with „Bitte das Passwort angeben.“ Hosts of the Logis installation itself (`db`, `backend`, `frontend`, `backup`) and link-local addresses MUST be rejected. Saving MUST test the connection and reject unreachable or wrongly authenticated mailboxes with „Das Postfach ist nicht erreichbar oder die Anmeldung ist fehlgeschlagen“.

#### Scenario: Set up the mailbox
- **WHEN** Anna enters the IMAP data of the folder "Buchungen" and the cut-off date 2026-11-01
- **THEN** the settings are saved, and the password field shows only that a password is set

#### Scenario: Wrong password
- **WHEN** Anna saves the mailbox with a wrong password
- **THEN** the system rejects this with the message „Das Postfach ist nicht erreichbar oder die Anmeldung ist fehlgeschlagen“

#### Scenario: Encryption switched off
- **WHEN** Anna switches off encryption without entering the password again
- **THEN** the system rejects this with „Bitte das Passwort angeben.“, and the stored password is not sent anywhere

#### Scenario: Internal host
- **WHEN** Anna enters `db` as the IMAP host
- **THEN** the system rejects this with „Das Postfach ist nicht erreichbar oder die Anmeldung ist fehlgeschlagen“ without connecting
