# Proposal

## Why

To block dates for their own use, owners look for a free period in the occupancy calendar, record the owner use by hand and then write a mail to the agency that manages the holiday home, asking it to block the period. The agency later confirms with an „Eigentümerblockung“ mail, which Logis already matches to the owner use. Choosing the period directly in the calendar and getting the mail text ready to copy saves the manual steps and the typing of dates.

## What Changes

- In the occupancy calendar, a user who may record bookings picks a period with two taps: the arrival day, then the departure day. Free days in between are highlighted; a period that overlaps a booking is refused.
- The pick opens „Eigenbelegung eintragen“ with unit and period set and the agency preset to the unit's managing agency („Verwalter“): the agency of the unit's latest owner use that has one. Saving records the owner use immediately.
- After saving, the dialog shows a generated German mail to the managing agency: recipient address, subject and text with the property name the agency uses, the period and the number of nights, signed with the user's name. Text and subject can be edited, then copied, or opened in the mail program.
- The same mail text can be opened later from the page of an owner use.
- Agencies get an optional contact address, edited on the page „Vermittler“ (new column, existing agencies get none).

## Capabilities

### New Capabilities

- `owner-block-request`: the mail asking the managing agency to block an owner use: who it goes to, what it says, how it is copied or opened.

### Modified Capabilities

- `occupancy`: new requirement „Pick an owner use in the calendar“.
- `agencies`: new requirement „Contact address“.

## Impact

- Backend (`vacationrental`): migration adding `agencies.contact_email`; agency API and service; unit view gains the managing agency; new endpoint for the mail text of an owner use.
- Frontend (`modules/vacationrental`): `CalendarGrid` and `KalenderPage` (day selection), a new owner-use dialog with the mail step, booking page of an owner use, `VermittlerPage`.
- Tests: backend agency and owner-use tests, frontend calendar, dialog and agency tests, a new e2e test and `e2e/COVERAGE.md`.
