# Proposal

## Why

Utility statements for tenants (change `utility-statements`) need to know how the costs of a property are shared: the living area of its units, the occupants of each tenancy, and which costs may be passed on by which key. None of this is recorded today. This change records it; it is the first of two changes for utility statements.

## What Changes

- **Living area** of a unit in m², optional, editable with the unit.
- **Occupants** of a tenancy: the number of persons living in the unit, optional, editable with the tenancy.
- **Allocation of a cost:** every cost gets an allocation:
  - on the property: „nicht umlagefähig“, „nach Wohnfläche“, „nach Personen“ or „je Einheit gleich“;
  - on a unit: „nicht umlagefähig“ or „umlagefähig“, then it is charged to that unit's tenancy in full („direkt“).
  A new cost suggests the allocation of the latest cost of the same category on the same property.
- The finance overview of a property shows the allocation of each cost.

Existing costs become „nicht umlagefähig“; existing units and tenancies get no area and no occupants.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `properties`: living area of units.
- `tenancies`: occupants of a tenancy.
- `property-finances`: allocation of costs.

## Impact

- Backend: core migration for `core.units.living_area` and `core.property_costs.allocation`; long-term rental migration for `longtermrental.tenancies.occupants`. Views and inputs of units, costs and tenancies.
- Frontend: unit dialog, cost dialog and list, tenancy dialog and page.
- No end-to-end journey of its own; the next change's journey uses these fields. Existing journeys for units, costs and tenancies keep running.
