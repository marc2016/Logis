# Design

## Context

See proposal.md. Bookings live in `vacationrental.bookings` (JPA entity `Booking`); owner uses are bookings with `kind = 'OWNER'`. The mail import rebuilds an owner use through `BookingInput.ownerUse(...)` and `apply(...)` when a notice moves its period or sets its number, and proposed changes are applied field by field. The calendar feed (`CalendarFeed`) and the occupancy evaluation read bookings of a unit.

## Goals / Non-Goals

**Goals:** labels that stay consistent per unit and can be counted; a note that no automatic path overwrites.

**Non-Goals:** renaming or merging labels in a management page, labels on guest bookings, notes in the feed, search by note.

## Decisions

### D1: Tables

New migration in `vacationrental`:
- `bookings.note VARCHAR(2000)` (nullable).
- `owner_labels` (`id`, `unit_id`, `name VARCHAR(64)`, unique on `unit_id, lower(name)`).
- `booking_labels` (`booking_id` → bookings ON DELETE CASCADE, `label_id` → owner_labels, primary key both).

Alternative: a text array on the booking. Rejected: case-insensitive reuse and counting per label are simpler with a label table, and a rename later only touches one row.

### D2: API

The booking request and view get `note` and `labels` (list of names). The service resolves names to the unit's labels, trimming and comparing case-insensitively, and creates missing ones. Guest bookings with labels are rejected with „Nur eine Eigenbelegung kann Labels haben.“. `GET /api/vacationrental/units/{id}/owner-labels` returns the unit's labels still referenced by an owner use, sorted by name. Labels without references are removed when the last owner use drops them, so the offer stays clean.

When an owner use moves to another unit, its labels are resolved again on the new unit by name.

### D3: Mail and proposals keep note and labels

Mail paths call `apply` with a `BookingInput` built from mail values. Note and labels are not part of that input: `apply` leaves them alone, and only the user-facing create and update set them. A test per path (owner block notice move, number set on a hand-recorded owner use, applied proposed change) checks that note and labels survive.

### D4: Display

- Calendar: the bar text becomes „Eigenbelegung · A, B“; the existing truncation applies, the tooltip shows the full text.
- Feed: title „Eigenbelegung · A, B“; the description never includes the note.
- Evaluation: the yearly overview response gets `ownerLabels: [{label, nights}]`, with `label: null` for owner uses without labels („ohne Label“), counted with the same night counting per year as owner-use nights.
- Booking dialog and page: a textarea „Notiz“; for owner uses a multi-select with typing („Wer war da?“) using the labels endpoint.

## Risks / Trade-offs

- [A typo creates a new label] → reuse is case-insensitive and the picker offers existing labels first; a management page can follow later.
- [Notes visible to viewers may contain personal data] → the user chose this; the feed, which can reach people without access, never contains notes.

## Migration Plan

Additive only: a nullable column and two new tables. Existing bookings keep all data and get no note and no labels. Rollback: older versions ignore the column and tables.
