# Tasks

## 1. Booking page

- [x] 1.1 Show „Abrechnung ansehen“ in the header of a booking on a statement, linking to the statement page with the booking as back target (design D1, D2). Verify with `BookingPage.test.tsx` cases: settled booking links to `/ferienvermietung/abrechnungen/<id>` and the statement's back link reads „Zurück zur Buchung“; planned booking shows no link; cancelled booking on a statement shows it.

## 2. End-to-end

- [x] 2.1 In `booking-calendar.spec.ts`, after settling the booking, open it and follow „Abrechnung ansehen“, then back. Update the bookings row of `e2e/COVERAGE.md`. Verify on desktop and phone.

## 3. Verification

- [x] 3.1 Run `cd frontend && npm test && npm run lint && npm run build` and the end-to-end suite. All must be green.

## Workflow follow-up

- Archive with `/opsx:archive` and sync the `bookings` spec.
