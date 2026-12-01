# Design

## Context

See proposal.md. Labels live in `vacationrental.owner_labels` (per unit, unique on `lower(name)`) and `booking_labels`; `OwnerLabelStore` removes labels without owner uses.

## Decisions

### D1: API

Under `/api/vacationrental/units/{unitId}/owner-labels/manage`:
- `GET` → `[{id, name, ownerUses, nights}]` (nights of owner uses that are not cancelled, all years); VIEWER on the unit.
- `PUT /{labelId}` `{name}` → rename; `POST /{labelId}/merge` `{targetId}`; `DELETE /{labelId}`. EDITOR on the unit; a label of another unit is „Label nicht gefunden“ (404).
The existing `GET /units/{unitId}/owner-labels` (names for the picker) stays.

Ids instead of names in the paths, so renaming and merging cannot mix up spellings.

### D2: Merge in SQL

`INSERT INTO booking_labels SELECT booking_id, target FROM booking_labels WHERE label_id = source ON CONFLICT DO NOTHING`, then delete the source label (its links cascade). Rename uses the unique index; a violation becomes the message of the spec.

### D3: Frontend

Page „Labels“ (`/ferienvermietung/labels`) with the unit select of the other pages, a table, and per row the actions „Umbenennen“ (dialog), „Zusammenführen“ (dialog with a select of the other labels) and „Löschen“ (confirm button). Booking queries are invalidated after a change, so calendar and booking pages show the new names.

## Risks / Trade-offs

- [Merging is not undoable] → the dialog names both labels and the number of owner uses that move.

## Migration Plan

No schema change.
