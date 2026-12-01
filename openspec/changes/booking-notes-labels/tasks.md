# Tasks

## 1. Backend

- [x] 1.1 Migration for the note column, `owner_labels` and `booking_labels` (design D1). Verify with a migration test pinned to the previous version: existing bookings unchanged, no note, no labels.
- [x] 1.2 Note and labels in the booking API and service, labels endpoint, label cleanup and unit move (design D2). Verify with `BookingNotesLabelsTest` for each scenario of „Booking note“ and „Labels of owner uses“, incl. viewer sees the note and guest bookings reject labels.
- [x] 1.3 Mail and proposal paths keep note and labels (design D3). Verify with tests for an owner block notice moving the period, a notice setting the number of a hand-recorded owner use, and an applied proposed change.
- [x] 1.4 Feed title with labels and no note; evaluation `ownerLabels` (design D4). Verify with `CalendarLinksTest` and `OccupancyTest` cases for the new scenarios.

## 2. Frontend

- [ ] 2.1 Note field in the booking dialog and on the booking page; label picker for owner uses (design D4). Verify with frontend tests: save note, choose existing and new labels, viewer sees the note without editing.
- [ ] 2.2 Calendar bar text with labels and the evaluation list „Eigenbelegung nach Label“. Verify with `Kalender.test.tsx` and `Auswertung.test.tsx`.

## 3. End-to-end

- [ ] 3.1 `e2e/tests/booking-notes-labels.spec.ts`: owner use with two labels, label offered on the next owner use, bar text in the calendar, note on a guest booking. Row in `e2e/COVERAGE.md`. Verify on desktop and phone.

## 4. Verification

- [ ] 4.1 Run backend and frontend tests, lint, build and the affected end-to-end tests (`booking-calendar`, `owner-use`, `evaluation`, `subscription`, `layout`, the new spec). All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the specs `bookings`, `occupancy` and `calendar-subscription`.
