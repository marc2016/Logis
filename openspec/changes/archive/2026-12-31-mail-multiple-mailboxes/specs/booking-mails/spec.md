## MODIFIED Requirements

### Requirement: Unit mapping per agency
The system SHALL map the property name of a mail to a unit per agency, where the agency is the one resolved from the mail through the shared list of agencies. The first time a name is unknown, the mail MUST stay in the inbox as „Einheit zuordnen“. Once the user assigns a unit, the mapping MUST be remembered, and that mail and later mails with this name MUST be processed with it. Mappings MUST stay per mailbox owner, MUST follow their agency when it is renamed or merged, and MUST be found through any of the agency's mail names. Only units on which both the mailbox owner and the assigning user have at least `EDITOR` MUST be offered and accepted. In a shared mailbox, assigning SHALL need „Bearbeiten“ on the mailbox, and only waiting mails in mailboxes the assigning user may edit MUST be processed again right away.

#### Scenario: Two names for one house
- **WHEN** Anna has assigned "Haus Waldeck - Talstadt" (Fewo & Meer) and "Ferienhaus Waldeck" (Holidu) to the same unit
- **THEN** mails of both agencies create bookings on that unit without asking again

#### Scenario: Mapping survives renaming
- **WHEN** Anna has assigned "Ferienhaus Waldeck" for „VVV-Stadt- und Citymarketing Talstadt e.V.“ and then renames that agency to „VVV Talstadt“
- **THEN** the next VVV mail for "Ferienhaus Waldeck" creates a booking without asking for the unit again

#### Scenario: Assign in a shared mailbox
- **WHEN** Bert has „Bearbeiten“ on Anna's mailbox and on the unit "Haus Waldeck", and assigns it to a waiting mail
- **THEN** the mail is processed with Anna's rights, and later mails with this name use the unit in all of Anna's mailboxes

#### Scenario: Unit the mailbox owner may not edit
- **WHEN** Bert assigns a unit on which Anna has no „Bearbeiten“
- **THEN** the system rejects this, and no mapping is stored
