# Proposal

## Why

Labels of owner uses are created by typing (change booking-notes-labels). Typos and two spellings of the same visitors split the evaluation „Eigenbelegung nach Label“, and a label can only be removed by editing every owner use that carries it.

## What Changes

- New page „Labels“ in the vacation rental: the owner-use labels of a chosen unit with the number of owner uses and nights per label.
- **Umbenennen:** a label gets a new name on all its owner uses at once; a name that already exists on the unit is rejected with a hint to merge.
- **Zusammenführen:** a label is merged into another label of the same unit; its owner uses carry the target label afterwards, and an owner use with both keeps it once.
- **Löschen** with a confirmation that names the number of owner uses: the label is removed from them; the owner uses stay.
- Viewers see the page without actions.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `bookings`: managing the labels of owner uses per unit.

## Impact

- Backend, module `vacationrental`: endpoints to list, rename, merge and delete labels of a unit; no migration.
- Frontend: page „Labels“ with navigation entry, dialogs for rename and merge.
- End-to-end: one journey to rename and merge labels.
