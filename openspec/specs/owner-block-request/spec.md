# owner-block-request Specification

## Purpose

Prepares the mail an owner sends to the agency that manages their holiday home, asking it to block an owner use, so that the owner only has to copy it or open it in their mail program.

## Requirements

### Requirement: Managing agency of a unit
The managing agency („Verwalter“) of a vacation rental unit SHALL be the agency of the unit's most recently recorded owner use that has an agency, cancelled or not. A unit without such an owner use MUST have no managing agency. When recording an owner use, the agency SHALL be preset to the unit's managing agency and SHALL stay changeable.

#### Scenario: Preset from the last owner use
- **WHEN** the last owner use on "Haus Waldeck" with an agency was blocked through „Fewo & Meer“, and Anna records a new owner use there
- **THEN** the agency is preset to „Fewo & Meer“

#### Scenario: No owner use yet
- **WHEN** Anna records the first owner use on "Haus Waldeck"
- **THEN** no agency is preset

### Requirement: Mail text for an owner use
For an owner use, the system SHALL generate a German mail asking its agency to block the period. The subject SHALL read „Eigentümerblockung <Objekt>: <Anreise> – <Abreise>“. The text SHALL greet with „Guten Tag,“, ask to block the property for an owner use from arrival to departure with the number of nights, and close with „Vielen Dank und freundliche Grüße“ and the user's display name. Dates MUST be written as `dd.MM.yyyy`.

#### Scenario: Text for June
- **WHEN** Anna, displayed as „Anna Admin“, has an owner use on "Haus Waldeck" from 2027-06-09 to 2027-06-14 with agency „Fewo & Meer“, which refers to the unit as „Haus Waldeck - Talstadt“ in Anna's mails
- **THEN** the subject reads „Eigentümerblockung Haus Waldeck - Talstadt: 09.06.2027 – 14.06.2027“, and the text names „Haus Waldeck - Talstadt“, „vom 09.06.2027 bis 14.06.2027 (5 Nächte)“ and ends with „Anna Admin“

### Requirement: Property name in the mail
`<Objekt>` in the mail SHALL be the name under which the owner use's agency refers to the unit in the user's mails, if one is assigned, otherwise the unit's name.

#### Scenario: No name from mails
- **WHEN** the agency has no name assigned to "Haus Waldeck" in Anna's mails
- **THEN** the mail names „Haus Waldeck“

### Requirement: Access to the mail text
Only users with at least `EDITOR` on the unit SHALL get the mail text. For other users and for guest bookings, requesting it MUST answer HTTP 404.

#### Scenario: Viewer
- **WHEN** Dieter, as `VIEWER` of the property, requests the mail text of the owner use
- **THEN** the system answers HTTP 404

#### Scenario: Guest booking
- **WHEN** Anna requests the mail text of a guest booking
- **THEN** the system answers HTTP 404

### Requirement: Copy or send the mail
After an owner use is recorded from the calendar, the dialog SHALL show the mail with recipient, subject and text, and SHALL offer „Text kopieren“, „Betreff kopieren“ and „Im Mailprogramm öffnen“. Subject and text SHALL be editable before copying or opening; edits MUST NOT be stored. The page of an owner use SHALL offer the same mail with „Mail an Verwalter“ to users with at least `EDITOR`.

#### Scenario: Copy the text
- **WHEN** Anna records an owner use from the calendar and clicks „Text kopieren“
- **THEN** the clipboard holds the mail text, and the dialog confirms „Text kopiert.“

#### Scenario: Open in the mail program
- **WHEN** Anna edits the text and clicks „Im Mailprogramm öffnen“
- **THEN** a new mail opens with the shown subject and the edited text

#### Scenario: Later from the owner use
- **WHEN** Anna opens the page of the owner use a week later and clicks „Mail an Verwalter“
- **THEN** the same mail is shown

### Requirement: Recipient of the mail
The recipient SHALL be the contact address of the owner use's agency and SHALL be copyable and used by „Im Mailprogramm öffnen“. Without an agency the dialog MUST say „Kein Verwalter hinterlegt“, and without a contact address „Keine Kontaktadresse für <Vermittler>“; in both cases it SHALL still offer the text.

#### Scenario: Address of the agency
- **WHEN** „Fewo & Meer“ has the contact address `eigentuemer@fewo.example.org` and Anna clicks „Im Mailprogramm öffnen“
- **THEN** the new mail is addressed to `eigentuemer@fewo.example.org`

#### Scenario: Agency without contact address
- **WHEN** the owner use's agency „VVV Talstadt“ has no contact address
- **THEN** the dialog shows „Keine Kontaktadresse für VVV Talstadt“ and still offers „Text kopieren“
