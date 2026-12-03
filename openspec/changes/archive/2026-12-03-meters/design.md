# Design

## Context

See proposal.md. Costs (`PropertyCost`) hang off a property or a unit and use `PropertyAccess` for roles; documents use `DocumentOwnerType` beans with categories and image previews (change tenancy-unit-documents).

## Decisions

### D1: Tables

`core.meters` (`id`, `property_id` FK cascade, `unit_id` nullable FK cascade, `kind` HEAT/HOT_WATER/COLD_WATER/ELECTRICITY, `number`, `measure` KWH/CUBIC_METRES/UNITS, `note`, `archived`, `version`, `created_at`). `core.meter_readings` (`id`, `meter_id` FK cascade, `reading_date`, `value NUMERIC(14,3) >= 0`, `created_at`, unique `(meter_id, reading_date)`).

### D2: Service and API

`MeterService` with `PropertyAccess`: `GET /api/properties/{id}/meters` returns the visible meters with all readings (newest first) and the consumption to the previous reading; `POST /api/properties/{id}/meters`, `PUT /api/meters/{id}`, `POST /api/meters/{id}/archive`, `DELETE /api/meters/{id}` (only without readings); `POST /api/meters/{id}/readings`, `PUT`/`DELETE /api/meter-readings/{id}`. The monotony check compares with the nearest readings before and after the date. A public `Meters` API for part 2 returns readings of the meters of a property in a period.

### D3: Photos

Owner type `realestate.reading` (read and write like the meter). The frontend uploads the photo after saving the reading and shows it with the document list's preview. Deleting a reading deletes its photos; deleting the property deletes all.

### D4: Frontend

Section „Zähler“ on the property page below „Dokumente“: grouped by „Ganzes Objekt“ and unit, one row per meter with kind, number, last reading and consumption; „Ablesung erfassen“ (dialog: date, value, photo) and an expandable history with correct and delete. „Zähler“ adds a meter (dialog: target, kind, number, measure, note).

## Risks / Trade-offs

- [Meter rolled over or replaced mid-year] → archive and add a new meter; part 2 adds the consumption of both.

## Migration Plan

New tables only.
