# Design

## Context

- Owner uses are bookings with `kind = OWNER_USE` in `vacationrental.bookings`, with an optional `agency_id`. The import already lets an incoming „Eigentümerblockung“ give its booking number to an owner use recorded by hand with the same unit and period (`ImportEngine.ownerBlock`), so a hand-recorded owner use and the agency's confirmation meet without duplicates.
- Agencies (`vacationrental.agencies`) are one shared list; every signed-in user may edit them.
- `vacationrental.unit_mappings(owner_user_id, agency_id, property_name, unit_id)` holds the names under which an agency refers to a unit in a user's mails.
- The calendar (`KalenderPage` + `CalendarGrid`) renders one row per month with day cells and booking bars; bars open the booking. `BookingDialog`/`BookingForm` record bookings, including owner uses with labels and note.
- Mail addresses entered by users are validated with `core.mail.EmailAddress.require`.

## Goals / Non-Goals

**Goals:** pick the period in the calendar, record the owner use in one dialog, then show the mail ready to copy or open.

**Non-Goals:** sending the mail from Logis (the owner writes from their own mailbox, where the agency's reply arrives); a configurable template; a stored per-unit agency setting; an „angefragt“ state for owner uses.

## Decisions

**D1 – Managing agency is derived.** `RentalUnitView` gains `managingAgency` (`{id, name}` or null): the agency of the unit's owner use with an agency and the highest `created_at` (then `id`), cancelled ones included since a cancelled block still names the agency. One query per units request (`DISTINCT ON (unit_id)` over owner uses of the visible units). *Alternative:* a new `unit_settings` table with an explicit choice. Rejected for now: needs its own UI and migration, while every owner use already carries the agency; existing owner uses imported from block notices give the right answer from day one.

**D2 – Mail text on the server.** `GET /api/vacationrental/bookings/{id}/block-request` returns `{agency: {id, name, contactEmail} | null, subject, text}`. It checks `EDITOR` like booking documents and answers 404 for guest bookings. The property name comes from `unit_mappings` for (current user, agency, unit), first by name if several; otherwise the unit label used in notifications (property name, plus „, Einheit“ for multi-unit properties). The display name comes from a new `UserContacts.ownDisplayName(userId)` in core's public API. *Alternative:* build the text in the frontend. Rejected: the mapping lookup and the display name are server data, and a server function is easy to test with exact text.

**D3 – Text template** (German, `\n` line breaks):
```
Guten Tag,

bitte blockieren Sie das Objekt <Objekt> vom <Anreise> bis <Abreise> (<n> Nächte) für eine Eigenbelegung.

Vielen Dank und freundliche Grüße
<Anzeigename>
```
„1 Nacht“ in the singular.

**D4 – Contact address.** Migration `V20261206.1200__vacationrental_agency_contact_email.sql` adds `contact_email VARCHAR(254)` (nullable; existing rows stay null). `PUT /api/vacationrental/agencies/{id}/contact` with `{contactEmail, version}` (blank clears), validated with `EmailAddress.require`; `AgencyView` gains `contactEmail`. Edited in the edit dialog of an agency on `VermittlerPage` and shown as a column of the list.

**D5 – Picking in the calendar.** `CalendarGrid` gets an optional `pick` prop (state and handlers) so day cells become buttons only when picking is allowed; bars keep their own click. State lives in `KalenderPage`: `null → {arrival} → dialog`. A night is occupied when a not-cancelled booking has `arrival <= day < departure`; the check runs on the bookings already loaded for the shown year plus neighbours. The server's overlap check stays the final guard (its error is shown in the dialog). Hover highlight uses pointer events; on touch the highlight follows the second tap only. Escape and an „Abbrechen“ button in the hint bar clear the pick.

**D6 – Dialog.** New `OwnerUseDialog`: step 1 is `BookingForm` locked to `OWNER_USE` with unit, arrival, departure and agency preset (new optional defaults on `BookingForm`); step 2 (`BlockRequestMail`) loads D2 and shows recipient, editable subject (input) and text (textarea), „Text kopieren“, „Betreff kopieren“, „Adresse kopieren“, and a `mailto:` link built from the edited values with `encodeURIComponent`. The booking page of an owner use opens `BlockRequestMail` in a dialog via „Mail an Verwalter“.

## Risks / Trade-offs

- [Clipboard API needs a secure context] → Production runs behind HTTPS; on failure a toast says „Kopieren nicht möglich“ and the text stays selectable.
- [Very long `mailto:` URLs] → Texts are a few hundred characters, well below common limits.
- [Derived managing agency is wrong after a one-off block through another agency] → The agency stays changeable in the dialog; the next owner use follows the latest choice.

## Migration Plan

One additive migration (nullable column). No data change. Rollback: revert the code; the column can stay.
