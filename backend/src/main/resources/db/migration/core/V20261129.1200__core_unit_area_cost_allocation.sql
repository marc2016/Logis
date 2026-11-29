-- Basis for utility statements (change utility-cost-basis): the living area of units and the allocation of costs.
-- Existing units get no area; existing costs become „nicht umlagefähig“ (NONE).
ALTER TABLE core.units
    ADD COLUMN living_area NUMERIC(8, 2) CHECK (living_area > 0);

ALTER TABLE core.property_costs
    ADD COLUMN allocation VARCHAR(16) NOT NULL DEFAULT 'NONE'
        CHECK (allocation IN ('NONE', 'AREA', 'OCCUPANTS', 'UNITS', 'DIRECT')),
    -- A cost on the property needs a key; a cost on a unit is charged to that unit directly.
    ADD CONSTRAINT property_costs_allocation_target CHECK (
        (unit_id IS NULL AND allocation <> 'DIRECT') OR (unit_id IS NOT NULL AND allocation IN ('NONE', 'DIRECT')));
