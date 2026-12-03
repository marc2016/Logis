# Proposal

## Why

Today's mark in the occupancy calendar uses the primary colour and is easy to miss among the bars; the owner wants it red.

## What Changes

- The cell of today gets a red frame, and its day number a red background with white text, on wide and narrow calendars.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `occupancy`: today marked in red.

## Impact

Frontend only: `CalendarGrid.tsx` and its test.
