## ADDED Requirements

### Requirement: Booking note
Every booking, guest booking or owner use, SHALL have an optional free note of at most 2000 characters. Users with at least `EDITOR` on the unit SHALL edit it in the booking dialog and on the booking page; everyone who sees the booking SHALL see the note on the booking page. Importing mails, applying proposed changes and moving an owner use by mail MUST NOT change the note. Existing bookings SHALL have no note.

#### Scenario: Note on a guest booking
- **WHEN** Anna writes „Anreise erst gegen 20 Uhr, Hund dabei“ as the note of booking 250903
- **THEN** the booking page shows the note, also to Dieter, who may only view "Haus Waldeck"

#### Scenario: Note kept when a change is applied
- **WHEN** booking 250903 has a note and Anna applies a proposed change of its departure from a mail
- **THEN** the departure changes and the note stays

#### Scenario: Too long
- **WHEN** Anna saves a note with 2001 characters
- **THEN** the system rejects it with „Die Notiz darf höchstens 2000 Zeichen lang sein.“

### Requirement: Labels of owner uses
An owner use SHALL carry any number of labels naming who stayed. Labels SHALL belong to the unit: when editing an owner use, the labels already used on the unit SHALL be offered, and a new label SHALL be created by typing it. Labels are compared without regard to case and surrounding spaces, so „familie a“ selects the existing „Familie A“. A label SHALL have at most 64 characters. Guest bookings MUST NOT carry labels. Moving an owner use or setting its booking number by mail MUST NOT change its labels. A label no owner use refers to any more SHALL no longer be offered.

#### Scenario: Two labels on an owner use
- **WHEN** Anna records an „Eigenbelegung“ on "Haus Waldeck" from 2027-06-09 to 2027-06-14 with the labels „Familie A“ and „Freunde B“
- **THEN** the owner use shows both labels, and the next owner use on "Haus Waldeck" offers „Familie A“ and „Freunde B“

#### Scenario: Same label, other spelling
- **WHEN** „Familie A“ exists on "Haus Waldeck" and Anna types „ familie a “ on another owner use
- **THEN** the owner use gets the existing label „Familie A“ and no second label is created

#### Scenario: Labels kept when the period moves by mail
- **WHEN** owner use 275001 has the label „Familie A“ and an owner block notice moves it to 2027-06-10 – 2027-06-14
- **THEN** the owner use runs from 2027-06-10 and still has the label „Familie A“

#### Scenario: Labels of another unit
- **WHEN** Anna edits an owner use on „Whg. 1“
- **THEN** the labels of "Haus Waldeck" are not offered
