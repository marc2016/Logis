# Spec Delta

## ADDED Requirements

### Requirement: Pick an owner use in the calendar
A user who may record bookings on the shown unit SHALL be able to pick a period in the occupancy calendar by tapping the arrival day and then the departure day. The second tap SHALL open „Eigenbelegung eintragen“ with unit, arrival and departure set; labels and note SHALL stay optional, and saving SHALL record the owner use. Tapping a booking's bar SHALL still open the booking. Users with only `VIEWER` and archived units MUST NOT offer the pick.

#### Scenario: Pick in June
- **WHEN** Anna taps 9 June 2027 and then 14 June 2027 in the calendar of "Haus Waldeck"
- **THEN** „Eigenbelegung eintragen“ opens for "Haus Waldeck" from 2027-06-09 to 2027-06-14, and after saving the calendar shows its „Eigenbelegung“ bar without reloading

#### Scenario: Across the month boundary
- **WHEN** Anna taps 29 June 2027 and then 3 July 2027
- **THEN** the dialog opens from 2027-06-29 to 2027-07-03

#### Scenario: Viewer
- **WHEN** Dieter, as `VIEWER` of the property, taps a free day
- **THEN** nothing is picked

### Requirement: Feedback while picking
After the first tap the arrival day SHALL be marked and the calendar SHALL say „Abreisetag wählen“, highlighting the days from arrival to the hovered day. Tapping a day on or before the arrival day SHALL start over with that day. „Abbrechen“ or Escape SHALL drop the pick.

#### Scenario: Start over
- **WHEN** Anna taps 14 June 2027 and then 9 June 2027
- **THEN** 9 June is the marked arrival day and the calendar still says „Abreisetag wählen“

#### Scenario: Cancel
- **WHEN** Anna taps 9 June 2027 and then „Abbrechen“
- **THEN** no day is marked and no dialog opens

### Requirement: Picked period stays free
A day on which a booking that is not cancelled stays the night MUST NOT be pickable as arrival, and a period that contains such a night MUST be refused with „Der Zeitraum überschneidet sich mit einer Buchung“. The departure day of another booking SHALL be pickable as arrival.

#### Scenario: Changeover day
- **WHEN** a guest booking departs on 9 June 2027 and Anna taps 9 June and then 14 June
- **THEN** the owner use can be recorded from 2027-06-09 to 2027-06-14

#### Scenario: Period over a booking
- **WHEN** a guest booking stays from 11 to 12 June 2027 and Anna taps 9 June and then 14 June
- **THEN** the calendar says „Der Zeitraum überschneidet sich mit einer Buchung“ and opens no dialog
