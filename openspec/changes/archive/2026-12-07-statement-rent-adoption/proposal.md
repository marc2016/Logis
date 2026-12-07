# Proposal

## Why

Last-minute bookings often arrive by mail without a price, so they stay without an expected rent („Mietpreis“). The amount only turns up later, on the provider's statement. Today the user has to copy it into the booking by hand, so these bookings stay without a rent in the list, the evaluation and the statement checks.

## What Changes

- When a booking that has no expected rent gets a line on a statement, the line's gross becomes the booking's expected rent. This holds for lines assigned by hand, lines from an imported statement PDF and open lines assigned to a booking.
- The rent is only filled while it is empty. An expected rent the booking already has is never changed. Cancelled bookings are left out, because their gross is a cancellation fee and not a rent.
- A data migration fills the expected rent of existing bookings that have no rent, are not cancelled and are already on a statement.

## Capabilities

### New Capabilities

### Modified Capabilities
- `rental-statements`: a statement line fills a missing expected rent of its booking.

## Impact

- Backend: `StatementService` (`putLine`, `assignOpenLine`, which the statement mail import also goes through) and a setter on `Booking`.
- Migration `V20261207.1200__vacationrental_rent_from_statement.sql` (data only, no schema change).
- No API or frontend change: the booking list, the booking page and the evaluation already show the expected rent.
