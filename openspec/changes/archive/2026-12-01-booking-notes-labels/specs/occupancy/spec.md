## MODIFIED Requirements

### Requirement: Owner use in the calendar
The occupancy calendar SHALL show owner uses that are not cancelled as bars labelled „Eigenbelegung“, distinguishable from planned and settled guest bookings. An owner use with labels SHALL show them after „Eigenbelegung“, separated by „ · “ and joined by commas, where the bar has room, and always in its tooltip.

#### Scenario: Owner use in June
- **WHEN** Anna opens the calendar of "Haus Waldeck" for 2027 and an owner use runs from 2027-06-09 to 2027-06-14
- **THEN** the June row shows an „Eigenbelegung“ bar from 9 to 13 June, set apart from guest bookings

#### Scenario: Owner use with labels
- **WHEN** the owner use from 2027-06-09 to 2027-06-14 has the labels „Familie A“ and „Freunde B“
- **THEN** its bar reads „Eigenbelegung · Familie A, Freunde B“

## ADDED Requirements

### Requirement: Owner-use nights per label
The yearly overview of a unit SHALL list, below its table, the owner-use nights of the chosen year per label, most nights first. An owner use with several labels SHALL count its nights for each of them; owner uses without a label SHALL be listed as „ohne Label“. Nights SHALL be counted in the year as for the owner-use nights of the overview. Without owner uses in the year the list SHALL be hidden.

#### Scenario: Nights per label
- **WHEN** in 2027 "Haus Waldeck" has an owner use of 5 nights with „Familie A“ and „Freunde B“ and one of 3 nights with „Familie A“
- **THEN** the overview lists „Familie A“ with 8 nights and „Freunde B“ with 5 nights
