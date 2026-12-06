# Tasks

## 1. Agency contact address

- [x] 1.1 Add migration `V20261206.1200__vacationrental_agency_contact_email.sql` (nullable `contact_email VARCHAR(254)`, existing rows untouched), the field on `Agency`, `contactEmail` on `AgencyView` and `PUT /api/vacationrental/agencies/{id}/contact` validated with `EmailAddress.require` (design D4); verify in `AgenciesTest`: set, show, clear, invalid address refused with „Bitte eine gültige E-Mail-Adresse angeben.“, and in `AgencyMigrationTest` that existing agencies keep their data and have no address
- [x] 1.2 Edit the contact address per agency on `VermittlerPage` and show it in the list; verify in `Vermittler.test.tsx` (save, clear, error message)

## 2. Mail text on the server

- [x] 2.1 Add `UserContacts.ownDisplayName(userId)` to core's public API; verify `ModularityTest` passes
- [x] 2.2 Add `managingAgency` to `RentalUnitView` (design D1); verify in `OwnerUseTest`: latest owner use with an agency wins, cancelled ones count, a unit without one has none
- [x] 2.3 Add `GET /api/vacationrental/bookings/{id}/block-request` with subject and text as in design D2/D3; verify in `OwnerUseTest`: exact subject and text for 2027-06-09 to 2027-06-14 with a mapped agency name, unit name without mapping, „1 Nacht“, recipient with and without contact address, no agency, 404 for a `VIEWER` and for a guest booking

## 3. Picking in the calendar

- [ ] 3.1 Add `managingAgency` to the unit type, optional defaults (kind locked to owner use, arrival, departure, agency) to `BookingForm`, and the `pick` mode to `CalendarGrid` with state in `KalenderPage` (design D5); verify in `Kalender.test.tsx`: two taps open the dialog with the period, start over on an earlier day, cancel with „Abbrechen“ and Escape, changeover day allowed, overlap refused with „Der Zeitraum überschneidet sich mit einer Buchung“, across the month boundary, no pick for a `VIEWER`, bars still open the booking
- [ ] 3.2 Add `OwnerUseDialog` with the save step and `BlockRequestMail` (design D6); verify in `Kalender.test.tsx` that saving shows recipient, subject and text, editing changes the `mailto:` link, „Text kopieren“ writes the edited text to the clipboard and confirms „Text kopiert“, and the hints „Kein Verwalter hinterlegt“ and „Keine Kontaktadresse für VVV Talstadt“ appear
- [ ] 3.3 Offer „Mail an Verwalter“ on the page of an owner use for editors; verify in `BookingPage.test.tsx` (shown for an owner use, not for a guest booking or a `VIEWER`); run `npm run lint` and `npm run build`

## 4. End-to-end

- [ ] 4.1 Add `e2e/tests/owner-use-request.spec.ts` with invented data: set a contact address on an agency, record an owner use with that agency, pick a later period in the calendar with two taps, check the agency is preset, save, check recipient and text in the mail step and copy the text; verify on desktop and phone, and add the mail dialog to `e2e/tests/layout.spec.ts` at phone and tablet widths
- [ ] 4.2 Add an `owner-block-request` row to `e2e/COVERAGE.md` and extend the `occupancy` and `agencies` rows; verify every named test file exists

## Workflow follow-up

- Archive the change with `/opsx:archive` and sync the `occupancy`, `agencies` and new `owner-block-request` specs.
