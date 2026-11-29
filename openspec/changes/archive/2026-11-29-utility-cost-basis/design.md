# Design

## Context

See proposal.md. `core.units` has no area; `core.property_costs` has `property_id`, an optional `unit_id`, category and amount; `longtermrental.tenancies` has no occupants. The cost dialog lives in `core/realestate/CostDialog.tsx`, units in the property page, tenancies in `modules/longtermrental`.

## Goals / Non-Goals

**Goals:** the data utility statements need, recorded where it belongs, with sensible defaults.

**Non-Goals:** the statement itself; meter readings; heating cost rules (HeizkostenV) beyond direct amounts per unit; occupants over time (one number per tenancy).

## Decisions

### D1: Columns

- `core.units.living_area NUMERIC(8,2) NULL CHECK (living_area > 0)`.
- `core.property_costs.allocation VARCHAR(16) NOT NULL DEFAULT 'NONE'` with a check on `NONE, AREA, OCCUPANTS, UNITS, DIRECT`, plus a check: `unit_id IS NULL AND allocation <> 'DIRECT'` or `unit_id IS NOT NULL AND allocation IN ('NONE', 'DIRECT')`. Existing rows get `NONE` through the default.
- `longtermrental.tenancies.occupants SMALLINT NULL CHECK (occupants >= 1)`.

Alternative: allocation per category and property instead of per cost. Rejected: the same category may be split differently (e.g. water by persons in one house, direct in another), and per cost keeps the statement traceable. The suggestion from the latest cost gives the convenience of a per-category setting.

### D2: Suggestion

`GET /api/properties/{id}/costs/allocation-suggestion?categoryId=` returns the allocation of the latest cost with that category on the property; the dialog applies it when the category is chosen and the user has not touched the field.

### D3: Labels

`NONE` „nicht umlagefähig“, `AREA` „nach Wohnfläche“, `OCCUPANTS` „nach Personen“, `UNITS` „je Einheit gleich“, `DIRECT` „umlagefähig“ (on a unit). The cost list shows the label as a small badge.

## Risks / Trade-offs

- [Costs moved between property and unit] → Changing the target resets an incompatible allocation to „nicht umlagefähig“ and says so in the dialog.
- [Contributed items (statements) are no costs] → They are never allocable; only recorded costs are.

## Migration Plan

Two migrations with nullable columns or defaults; existing data unchanged in meaning. Rollback ignores the columns.
