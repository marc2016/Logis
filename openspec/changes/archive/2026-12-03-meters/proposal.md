# Proposal

## Why

Heating, water and electricity are billed by consumption, and the readings at the start and end of a year or a tenancy are the basis. Today Logis has no place for meters and readings; part 2 (`consumption-costs`) will share costs by them.

## What Changes

- **Meters** on a unit, or on the property for shared meters such as „Allgemeinstrom“: kind („Heizung“, „Warmwasser“, „Kaltwasser“, „Strom“), meter number, unit of measure (kWh, m³ or „Einheiten“ for heat cost allocators), optional note; archive when replaced.
- **Readings** per meter with date and value, optional photo as proof; a reading may not be lower than an earlier one or higher than a later one of the same meter.
- Section „Zähler“ on the property page with the last reading per meter, the history and „Ablesung erfassen“; consumption between two readings is shown.
- Access like costs: visible with any role on the target, changed with `EDITOR`.

## Capabilities

### New Capabilities

- `meters`: meters of units and properties, their readings and consumption.

### Modified Capabilities

None.

## Impact

- Backend, `core/realestate`: tables `core.meters` and `core.meter_readings` (migration), service, endpoints, document owner type for reading photos; deleted with the property.
- Frontend: section „Zähler“ with dialogs on the property page.
- End-to-end: meter with two readings and the consumption.
