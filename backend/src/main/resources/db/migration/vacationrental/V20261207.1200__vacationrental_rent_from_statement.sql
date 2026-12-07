-- Change statement-rent-adoption: bookings without expected rent that are already on a statement take the gross of
-- their line, e.g. last-minute bookings whose mail had no price. Cancelled bookings keep none: their gross is a fee.
UPDATE vacationrental.bookings b
SET expected_rent = l.gross,
    version       = b.version + 1
FROM vacationrental.statement_lines l
WHERE l.booking_id = b.id
  AND b.expected_rent IS NULL
  AND NOT b.cancelled
  AND b.kind <> 'OWNER';
