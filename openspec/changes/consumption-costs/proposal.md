# Proposal

## Why

Heating, hot water, water and electricity are billed by consumption, with a base share by living area for heating and hot water (HeizkostenV). Meters and readings exist since the change `meters`; the utility statement cannot use them yet.

## What Changes

- New allocation „nach Verbrauch“ for costs on the property, with the meter kind (Heizung, Warmwasser, Kaltwasser, Strom) and a base share in percent: the base share is shared by living area, the rest by consumption. Default 30 % for heating and hot water, which must stay between 30 % and 50 %; 0 % for the others.
- Consumption per unit from its meters of that kind (archived meters included) between the readings at the start and the end of the period, each within 31 days of the boundary.
- Change of tenant: readings on the move-in or move-out day give the tenancy's own consumption; without them the unit's consumption is split by days, and the statement names this as a hint.
- Missing data blocks settling: a long-term unit without a meter of the kind, or without a reading near a boundary.
- Settled statements freeze the consumption shares like all other shares; the PDF names the key and base share.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `property-finances`: the allocation „nach Verbrauch“.
- `utility-statements`: sharing costs by consumption.

## Impact

- Backend: migration for the allocation, meter kind and base share of costs and of frozen cost lines; `AllocableCosts` carries them; consumption from `Meters`; `UtilityCalculation` with consumption keys and hints; PDF text.
- Frontend: cost dialog fields, labels, hints on the statement page.
- End-to-end: a hot water cost by consumption in a settled statement.
