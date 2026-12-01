# Proposal

## Why

The owner wants to see who stayed during an owner use (family, friends) and to keep free remarks on any booking, such as a late arrival or something to check. Today an owner use carries no text at all and shows only as „Eigenbelegung“, and bookings have no note field.

## What Changes

- **Labels on owner uses:** an owner use can carry several labels (who was there). Labels already used on the unit are offered for selection; a new one can be typed in directly.
- **Labels shown:** in the bar of the occupancy calendar („Eigenbelegung · Familie A, Freunde B“), as the title of the owner use in the calendar feed, and in the evaluation as owner-use nights per label and year.
- **Note on every booking:** a free note on guest bookings and owner uses, visible to everyone with access to the unit, edited on the booking page and in the booking dialog. The calendar feed never contains notes.
- **Mail import keeps both:** an owner block notice that moves the period, a proposed change that is applied and a known booking number set by mail do not touch labels or note.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `bookings`: note on every booking; labels on owner uses.
- `occupancy`: owner-use bars show their labels; evaluation shows owner-use nights per label.
- `calendar-subscription`: owner uses titled with their labels; notes never in the feed.

## Impact

- Backend, module `vacationrental`: new migration (note column on bookings, labels table per unit and link table), booking API and service, calendar feed, occupancy evaluation. Mail import paths that rebuild an owner use keep note and labels.
- Frontend: booking dialog and page (note, label picker for owner uses), calendar bar text, evaluation table of labels.
- End-to-end: one journey for an owner use with labels and a note on a booking.
