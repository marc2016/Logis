# Design

## Context

`StatementService.putLine` writes a booking's line; the statement mail import (`StatementMailImport.assign`) calls it as the owner, so manual and imported lines share one path. `StatementService.assignOpenLine` writes lines from open lines separately. `putLine` already defaults the gross to the booking's expected rent; this change adds the opposite direction. `Booking` has an optimistic `@Version`; its rent is only set through `Booking.apply`.

## Goals / Non-Goals

**Goals:**
- Fill a missing expected rent from the statement line, for every way a line is created or changed.
- Fill existing bookings once with a migration.

**Non-Goals:**
- Keeping the rent in sync with later edits of the line. Once filled, the rent is the booking's own value; a later difference is shown by the existing „weicht vom Mietpreis ab“ marker.
- Remembering where the rent came from.
- Changing the import of booking mails.

## Decisions

### D1: Fill on save of the line, only while empty
After `putLine` and `assignOpenLine` save the line, a private helper sets `booking.expectedRent = line.gross` when the booking has no expected rent, is not cancelled and is not an owner use (owner uses cannot be on a statement anyway). It runs in the same transaction as the line. Doing it in one helper covers the import without touching `StatementMailImport`.

Alternative: show the line's gross as the rent without storing it. Rejected: the list's sorting and filtering, the evaluation and the review marker all read the stored rent, and the user asked for the value to be taken over.

### D2: Only empty rents, never cancelled bookings
An existing rent may be a deliberate value from a booking mail or entered by hand; a difference is already flagged on the statement page. The gross of a cancelled booking is a fee, so it would be a wrong rent.

### D3: Gross at the moment the line is first saved
If the line is saved again later with another gross (e.g. a corrected amount or an open line added to it), the rent is already set and stays. This keeps the rule simple; the statement page shows the difference.

### D4: Data migration
`V20261207.1200__vacationrental_rent_from_statement.sql` runs one `UPDATE vacationrental.bookings ... FROM vacationrental.statement_lines` for rows with `expected_rent IS NULL`, `NOT cancelled` and `kind <> 'OWNER'`, and increments `version` so that open edit forms do not overwrite the new value silently. No schema change, nothing is deleted.

## Risks / Trade-offs

- A gross that combines a booking with an extension on one line becomes the whole rent. That matches what the provider paid for the stay. → Accepted.
- A wrong gross entered first stays as rent after a correction of the line. → The statement page marks the difference; the rent can be edited on the booking.
