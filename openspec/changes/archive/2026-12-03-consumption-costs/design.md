# Design

## Context

See proposal.md. `PropertyCost.allocation` is an enum checked by a constraint (`property_costs_allocation_target`), frozen cost lines check `allocation IN (AREA, OCCUPANTS, UNITS, DIRECT)`. `UtilityCalculation` is pure and gets units, tenancies and costs; `Meters.ofProperty` returns meters with readings (oldest first).

## Decisions

### D1: Data

Migration: `core.property_costs` gets `meter_kind VARCHAR(16)` and `base_share SMALLINT`; the allocation check adds `CONSUMPTION`, allowed only on the property, with both new columns set exactly then. `longtermrental.utility_statement_costs` gets the same two columns and the allocation check adds `CONSUMPTION`. Existing rows keep NULLs.

### D2: Consumption

`ConsumptionReader` (longtermrental, pure) works on the meters of the property: for a unit, a kind and a range `[a, b]` it takes for each meter the reading nearest to `a` and to `b` within 31 days (preferring the exact day) and sums `end - start`. The period consumption per unit uses `[from, to]`. A tenancy that starts after `from` or ends before `to` uses its own range if both its boundary readings exist exactly on those days (start of tenancy or `from`, end of tenancy or `to`); otherwise its share of the unit consumption by days, with a hint. Results: consumption per unit and per tenancy, missing data and hints.

### D3: Calculation

`UtilityCalculation.Cost` gets `meterKind` and `baseShare`; `compute` gets the consumption per kind (unit totals and tenancy values). Base: `round(amount × base / 100)` shared like AREA; rest by `tenancy consumption / sum of all unit consumptions` (units not let long-term with meters count in the total). Owner remainder as before. The draft shows hints next to missing data; hints do not block settling.

### D4: Display

Labels: allocation „nach Verbrauch“, key text „nach Verbrauch Warmwasser (30 % nach Wohnfläche)“ on the statement page and in the PDF. Cost dialog: allocation „nach Verbrauch“ for property costs with „Zähler“ (kind) and „Grundanteil (%)“, defaulting by kind.

## Risks / Trade-offs

- [Readings not exactly on the boundaries] → the 31-day window accepts usual reading dates around New Year; exact readings at tenancy changes are needed for exact shares, otherwise days with a hint.

## Migration Plan

Additive columns and widened checks; existing costs and statements unchanged.
