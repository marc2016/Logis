-- Costs „nach Verbrauch“ with meter kind and base share (change consumption-costs). Existing costs keep NULLs.
ALTER TABLE core.property_costs
    ADD COLUMN meter_kind VARCHAR(16) CHECK (meter_kind IN ('HEAT', 'HOT_WATER', 'COLD_WATER', 'ELECTRICITY')),
    ADD COLUMN base_share SMALLINT CHECK (base_share BETWEEN 0 AND 100);
ALTER TABLE core.property_costs DROP CONSTRAINT property_costs_allocation_check;
ALTER TABLE core.property_costs ADD CONSTRAINT property_costs_allocation_check
    CHECK (allocation IN ('NONE', 'AREA', 'OCCUPANTS', 'UNITS', 'DIRECT', 'CONSUMPTION'));
ALTER TABLE core.property_costs DROP CONSTRAINT property_costs_allocation_target;
ALTER TABLE core.property_costs ADD CONSTRAINT property_costs_allocation_target CHECK (
    (unit_id IS NULL AND allocation <> 'DIRECT') OR (unit_id IS NOT NULL AND allocation IN ('NONE', 'DIRECT')));
ALTER TABLE core.property_costs ADD CONSTRAINT property_costs_consumption CHECK (
    (allocation = 'CONSUMPTION') = (meter_kind IS NOT NULL AND base_share IS NOT NULL));
