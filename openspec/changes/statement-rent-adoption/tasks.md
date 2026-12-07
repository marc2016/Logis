# Tasks

## 1. Rent from the statement line

- [x] 1.1 Add a setter for the expected rent on `Booking` and a helper in `StatementService` called after the line is saved in `putLine` and `assignOpenLine` (design D1–D3); verify in `StatementsTest`: a booking without rent gets the gross on assignment, a booking with rent keeps it (and the line still shows the difference), a cancelled booking gets none, an assigned open line fills it, removing the line keeps it
- [x] 1.2 Verify in `StatementMailImportTest` that an imported row for a booking without rent fills its expected rent with the row's gross

## 2. Existing bookings

- [x] 2.1 Add `V20261207.1200__vacationrental_rent_from_statement.sql` (design D4); verify in a new `StatementRentMigrationTest` that a booking without rent on a statement gets the gross and a higher version, and that cancelled bookings, bookings with a rent and bookings on no statement are unchanged

## 3. Checks

- [x] 3.1 Run `cd backend && ./mvnw test`

## Workflow follow-up

- Archive the change with `/opsx:archive` and sync the `rental-statements` spec.
