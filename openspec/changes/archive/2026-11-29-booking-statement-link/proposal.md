# Proposal

## Why

A statement page links to each of its bookings, but a booking does not lead back to its statement. To check how a stay was settled, the owner has to find the statement by hand.

## What Changes

- The header of a booking page shows „Abrechnung ansehen“ when the booking is on a statement, also for a cancelled booking with a cancellation payout. It opens the statement page; its back link returns to the booking.
- Viewers see the link too, as they may read statements.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `bookings`: the booking page links to the booking's statement.

## Impact

- Frontend only: `modules/vacationrental/pages/BookingPage.tsx` and its tests. The booking already carries `statementId`; no API or data change.
- End-to-end: `booking-calendar.spec.ts` follows the link once.
