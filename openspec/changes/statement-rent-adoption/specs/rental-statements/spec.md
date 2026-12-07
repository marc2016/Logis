# Spec Delta

## ADDED Requirements

### Requirement: Expected rent from the statement
When a booking without expected rent gets a line on a statement, whether assigned by hand, from an imported statement or from an open line, its expected rent SHALL be set to the line's gross. An expected rent the booking already has MUST NOT change, also when the line's gross differs or changes later. A cancelled booking MUST NOT get an expected rent from its line, because its gross is a cancellation fee. Removing the line MUST NOT remove the expected rent.

#### Scenario: Last-minute booking without price
- **WHEN** a booking without expected rent is assigned to a statement with gross 312,00
- **THEN** the booking shows a „Mietpreis“ of 312,00 €

#### Scenario: Imported statement
- **WHEN** an imported statement PDF has a row for the period of a booking without expected rent with gross 280,00
- **THEN** the booking's line has gross 280,00 and the booking an expected rent of 280,00

#### Scenario: Open line assigned
- **WHEN** an editor assigns an open line with gross 400,00 to a booking without expected rent
- **THEN** the booking has an expected rent of 400,00

#### Scenario: Rent already known
- **WHEN** a booking with expected rent 760,00 is assigned to a statement with gross 790,00
- **THEN** its expected rent stays 760,00 and the line shows „weicht vom Mietpreis ab“

#### Scenario: Cancellation fee
- **WHEN** a cancelled booking without expected rent is assigned with gross 80,00
- **THEN** the booking still has no expected rent

### Requirement: Expected rent of bookings already settled
Bookings that are already on a statement, have no expected rent and are not cancelled SHALL get the gross of their line as expected rent once, when the rule „Expected rent from the statement“ is introduced. Other bookings MUST stay unchanged.

#### Scenario: Existing bookings
- **WHEN** the system starts with this rule for the first time and a booking without expected rent is on a statement with gross 250,00
- **THEN** the booking has an expected rent of 250,00, and bookings that are cancelled, have an expected rent or are on no statement are unchanged
