## ADDED Requirements

### Requirement: Send the statement to the tenants
On a settled statement, a user with at least `EDITOR` on the property SHALL send the PDF of a tenancy with „An Mieter senden“, or of every tenancy with „Alle senden“. The mail SHALL go to every tenant of the tenancy with an e-mail address, with a copy to the sender's own address if they have one, carry the PDF as attachment and name the period and the result. The statement SHALL show per tenancy when and to which addresses it was last sent, and tenants without an address. A tenancy without any tenant address MUST NOT be sent and SHALL be named. Without an outgoing mail server sending MUST fail with „Für den Versand bitte zuerst den Mailserver einrichten.“ Sending again SHALL be possible.

#### Scenario: Send to all
- **WHEN** Anna chooses „Alle senden“ on the settled statement 2027 of „Haus Talblick“, and Erika Musterfrau has the address „erika@example.org“
- **THEN** „erika@example.org“ receives „Nebenkostenabrechnung 2027“ with the PDF attached, Anna receives a copy, and the statement shows it as sent with date and address

#### Scenario: Tenant without address
- **WHEN** the tenancy of Max Mustermann has no tenant address and Anna chooses „Alle senden“
- **THEN** the other tenancies are sent, and the statement names „Max Mustermann: keine E-Mail-Adresse“

#### Scenario: Draft
- **WHEN** the statement is still a draft
- **THEN** it offers no sending

## MODIFIED Requirements

### Requirement: Access to utility statements
Utility statements MUST be visible exactly to users with an effective role on the property. Only users with at least `EDITOR` on the property SHALL start, settle, cancel and send them. A user who sees only one unit SHALL see the results of that unit's tenancies only.

#### Scenario: Viewer of one unit
- **WHEN** Carla, with a role on „Whg. 2“ only, opens the statement
- **THEN** she sees the costs and the result of the tenancy of „Whg. 2“, but not that of „Whg. 1“
