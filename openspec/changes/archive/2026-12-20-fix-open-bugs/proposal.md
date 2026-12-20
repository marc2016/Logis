# Proposal

Issue: #4, #6, #7, #24, #25

## Why

A review on 2026-12-20 left five open bugs: a calendar feed that keeps working for a disabled user (#25), costs „nach Personen“ that put the share of units not let long-term on the tenants (#24), the English role label „Owner“ in the German UI (#6), duplicate row ids in the property finances (#4) and a development seed without long-term rental data (#7).

## What Changes

- A calendar feed is delivered only while its creator's account is enabled.
- „nach Personen“: every day of a unit that is not let long-term weighs like one person, as a vacant day of a long-term unit already does; this share is the owner's.
- The role `OWNER` is shown as „Vollzugriff“; the last-owner message reads „Es muss mindestens einen Benutzer mit Vollzugriff geben“.
- The finance list of a property gets unique row ids when a statement contributes several items with the same label.
- `dev/seed.sql` seeds tenancies, rent terms, rent payments, deposits, meters, allocable costs and a draft utility statement for the apartment building Lindenstraße.

## Capabilities

### New Capabilities

### Modified Capabilities
- `calendar-subscription`: feed access also requires an enabled creator.
- `utility-statements`: „nach Personen“ counts units not let long-term as one person per day.
- `object-sharing`: the last-owner message names „Vollzugriff“.

## Impact

- Backend: `CalendarLinkService`, `UserContacts.isActive`, `UtilityCalculation`, `SharingService`.
- Frontend: `roleLabel`, share texts, `PropertyFinances` row ids (`financeRows.ts`).
- Dev data: `dev/seed.sql`, `dev/README.md`. No migration. Settled utility statements are stored and do not change; drafts follow the new rule.
