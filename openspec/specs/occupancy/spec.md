# occupancy Specification

## Purpose

Occupancy shows how vacation rental units are used over time: a calendar of stays per unit with one row per month, and a yearly overview per unit with booked nights, occupancy rate and net income. It is derived from bookings and statements and stores no data of its own.

## Requirements

### Requirement: Occupancy calendar by year
The system SHALL show the occupancy calendar for one vacation rental unit chosen by the user as a table with one row per month and one column per day of the month, with one bar per booking that is not cancelled. It SHALL show one calendar year at a time: the last month of the previous year, the twelve months of the year, and the first month of the following year. It SHALL start with the current year. The user SHALL be able to page to the previous and the next year and to return to the current year with „Heute“, and the shown year SHALL be kept in the address. The months of the neighbouring years MUST be visually set apart from the year, and the current month MUST be marked. The calendar MUST fit the width of the screen without scrolling sideways. Every day SHALL show its number; where the day columns are wide enough, it SHALL also show its weekday as a two-letter abbreviation („Mo“, „Di“, „Mi“, „Do“, „Fr“, „Sa“, „So“). Saturdays and Sundays MUST be set apart by their background. Today MUST be marked in its cell in red: a red frame and its number on a red background. Planned and settled bookings MUST be distinguishable. Only units with an effective role for the user MUST be offered.

#### Scenario: November at the holiday home
- **WHEN** Anna opens the calendar of the unit "Haus Waldeck" in November 2026
- **THEN** they see in the row of November a bar from 6 to 8 November for booking "250905", marked as planned

#### Scenario: Record from the calendar
- **WHEN** Anna records a booking from the calendar view
- **THEN** the calendar shows its bar without reloading the page

#### Scenario: Unit-only user
- **WHEN** Carla, as `EDITOR` of "Whg. 2" only, opens the calendar
- **THEN** only "Whg. 2" can be chosen and the calendar shows its bookings

#### Scenario: Year with neighbouring months
- **WHEN** Anna opens the calendar in November 2026
- **THEN** they see the rows December 2025, January to December 2026 and January 2027, with December 2025 and January 2027 set apart and November 2026 marked as the current month

#### Scenario: Next year and back to today
- **WHEN** Anna pages to the next year and then chooses „Heute“
- **THEN** the calendar first shows December 2026 to January 2028 with 2027 as the year, and then again December 2025 to January 2027

#### Scenario: Year from the address
- **WHEN** Anna opens the calendar with the year 2028 in the address
- **THEN** the calendar shows December 2027 to January 2029

#### Scenario: Stay across the month boundary
- **WHEN** a booking runs from 2026-11-29 to 2026-12-02
- **THEN** the November row shows its bar on 29 and 30 November and the December row shows it on 1 December

#### Scenario: Stay across the year boundary
- **WHEN** a booking runs from 2026-12-30 to 2027-01-02
- **THEN** both the year 2026 and the year 2027 show its bar on 30 and 31 December and on 1 January

#### Scenario: Weekdays
- **WHEN** Anna opens the calendar for 2026 on a desktop screen
- **THEN** the cell of 20 November 2026 shows „20“ and „Fr“, and the cell of 21 November 2026 shows „Sa“ on the weekend background

#### Scenario: Today
- **WHEN** Anna opens the calendar on 20 November 2026
- **THEN** the cell of 20 November 2026 is marked in red as today, and no cell of another year shows that mark

#### Scenario: Today on a phone
- **WHEN** Anna opens the calendar on a phone on 28 November 2026
- **THEN** every month fits the screen width without scrolling sideways, the cell of 28 November shows „28“ without a weekday abbreviation and is marked as today, and 28 and 29 November have the weekend background

#### Scenario: Bar too short for its label
- **WHEN** on a phone a booking of two nights is too short to show its guest's name
- **THEN** its bar shows as much of the name as fits, and tapping it opens the booking

### Requirement: Counting nights and money
A booking SHALL count its nights from arrival up to the night before departure, and a stay across a month boundary MUST be split by night. Cancelled bookings MUST NOT count as nights. Money MUST NOT be split by night: settled amounts MUST count in the month of their statement date, the same as in the property finances, and planned rent in the month of arrival.

#### Scenario: Stay across the month boundary
- **WHEN** a booking from 2026-03-28 to 2026-04-04 with a net of 700.00 is on a statement dated 2026-04-05
- **THEN** March counts 4 nights and 0.00, April 3 nights and 700.00

### Requirement: Yearly overview per unit
The system SHALL show, for a vacation rental unit and a year, per month: booked nights, occupancy rate (booked nights / days of the month), owner-use nights, settled net and planned rent. Owner uses MUST NOT count as booked nights or towards the occupancy rate; their nights SHALL be shown on their own as owner-use nights. Settled net SHALL come from statement lines and planned rent from the expected rent of planned bookings, so the two are never added up. A cancellation payout SHALL count as settled net like any other statement line.

#### Scenario: Mixed month
- **WHEN** November 2026 has a settled stay of 9 nights with a net of 540.00 on a statement dated in November, and a planned stay of 2 nights with an expected rent of 248.58
- **THEN** the overview shows 11 nights, an occupancy rate of 37 %, 0 owner-use nights, a settled net of 540.00 and a planned rent of 248.58

#### Scenario: Viewer sees the overview
- **WHEN** Dieter, as `VIEWER` of the property, opens the overview of one of its units
- **THEN** they see the same figures as Anna

#### Scenario: Month with an owner use
- **WHEN** June 2027 has a planned stay of 4 nights and an owner use from 2027-06-09 to 2027-06-14
- **THEN** the overview shows 4 nights, an occupancy rate of 13 % and 5 owner-use nights

### Requirement: Owner use in the calendar
The occupancy calendar SHALL show owner uses that are not cancelled as bars labelled „Eigenbelegung“, distinguishable from planned and settled guest bookings. An owner use with labels SHALL show them after „Eigenbelegung“, separated by „ · “ and joined by commas, where the bar has room, and always in its tooltip.

#### Scenario: Owner use in June
- **WHEN** Anna opens the calendar of "Haus Waldeck" for 2027 and an owner use runs from 2027-06-09 to 2027-06-14
- **THEN** the June row shows an „Eigenbelegung“ bar from 9 to 13 June, set apart from guest bookings

#### Scenario: Owner use with labels
- **WHEN** the owner use from 2027-06-09 to 2027-06-14 has the labels „Familie A“ and „Freunde B“
- **THEN** its bar reads „Eigenbelegung · Familie A, Freunde B“

### Requirement: Charts of the yearly overview
Above the table of the yearly overview of a unit, the evaluation page SHALL show two charts for the chosen year, one bar group per month:
- „Belegung“: the occupancy rate, with owner-use nights stacked on top as their share of the month and in their own colour;
- „Einnahmen“: settled net and planned rent as separate bars.

Settled net and planned rent MUST NOT be added up. The charts MUST show the same figures as the table. Each chart SHALL have a text alternative naming what it shows.

#### Scenario: Mixed month
- **WHEN** Anna opens the overview of a unit for 2026, and November has 11 booked nights, no owner use, a settled net of 540.00 and a planned rent of 248.58
- **THEN** „Belegung“ shows a bar of 37 % for November, and „Einnahmen“ shows a bar of 540.00 and a separate bar of 248.58 for November

#### Scenario: Owner use
- **WHEN** June 2027 has 4 booked nights and 5 owner-use nights
- **THEN** „Belegung“ shows 13 % booked for June with the owner-use share stacked on top in another colour

#### Scenario: Phone
- **WHEN** Anna opens the evaluation page on a phone
- **THEN** both charts fit the screen width without horizontal scrolling, and the month labels are abbreviated

### Requirement: Previous year in the charts
The evaluation page SHALL offer the switch „Vorjahr einblenden“. When it is on, the charts of a unit SHALL also show the previous year as a line: the occupancy rate in „Belegung“ and the settled net in „Einnahmen“. The switch SHALL be kept in the page address.

#### Scenario: Compare with the previous year
- **WHEN** Anna switches on „Vorjahr einblenden“ for 2026
- **THEN** both charts show a line with the figures of 2025 next to the bars of 2026

#### Scenario: Reload
- **WHEN** Anna reloads the page with the switch on
- **THEN** the switch is still on

### Requirement: Overview of all units
The unit selection of the evaluation page SHALL offer „Alle Einheiten“. It SHALL show, for the chosen year, every vacation rental unit for which the user has an effective role, across properties, in a chart of the occupancy rate per unit and a chart of settled net and planned rent per unit. Each unit SHALL be labelled with its property. Units without a role for the user MUST NOT appear.

#### Scenario: Two properties
- **WHEN** Anna can see the unit „Haus Waldeck“ of one property and the units „Wohnung 1“ and „Wohnung 2“ of another, and chooses „Alle Einheiten“ for 2026
- **THEN** the charts and the table show all three units, each with its property name

#### Scenario: Same figures as the unit overview
- **WHEN** „Haus Waldeck“ has 120 nights and a settled net of 9,840.00 in 2026 in its yearly overview
- **THEN** its row under „Alle Einheiten“ shows 120 nights and 9,840.00

#### Scenario: Shared unit
- **WHEN** Dieter is `VIEWER` of one property only and chooses „Alle Einheiten“
- **THEN** only the units of that property appear

### Requirement: Table of all units
Below the charts of „Alle Einheiten“, a table SHALL list one row per unit and a total row, with nights, occupancy rate, owner-use nights, settled net and planned rent of the year. The year figures of a unit MUST equal the totals of its yearly overview.

#### Scenario: Total row
- **WHEN** „Wohnung 1“ has 80 nights and „Wohnung 2“ 60 nights in 2026
- **THEN** the total row shows 140 nights

### Requirement: Archived units in the comparison
Under „Alle Einheiten“, archived units and units of archived properties SHALL only be listed if they have nights, owner-use nights, settled net or planned rent in the chosen year.

#### Scenario: Archived unit without figures
- **WHEN** an archived unit has no bookings and no statements in 2026
- **THEN** it does not appear under „Alle Einheiten“ for 2026

#### Scenario: Archived unit with figures
- **WHEN** a unit archived in 2027 had a settled stay in 2026
- **THEN** it appears under „Alle Einheiten“ for 2026

### Requirement: Owner-use nights per label
The yearly overview of a unit SHALL list, below its table, the owner-use nights of the chosen year per label, most nights first. An owner use with several labels SHALL count its nights for each of them; owner uses without a label SHALL be listed as „ohne Label“. Nights SHALL be counted in the year as for the owner-use nights of the overview. Without owner uses in the year the list SHALL be hidden.

#### Scenario: Nights per label
- **WHEN** in 2027 "Haus Waldeck" has an owner use of 5 nights with „Familie A“ and „Freunde B“ and one of 3 nights with „Familie A“
- **THEN** the overview lists „Familie A“ with 8 nights and „Freunde B“ with 5 nights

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
