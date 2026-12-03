-- Frozen cost lines „nach Verbrauch“ (change consumption-costs). Existing lines keep NULLs.
ALTER TABLE longtermrental.utility_statement_costs
    ADD COLUMN meter_kind VARCHAR(16),
    ADD COLUMN base_share SMALLINT;
ALTER TABLE longtermrental.utility_statement_costs DROP CONSTRAINT utility_statement_costs_allocation_check;
ALTER TABLE longtermrental.utility_statement_costs ADD CONSTRAINT utility_statement_costs_allocation_check
    CHECK (allocation IN ('AREA', 'OCCUPANTS', 'UNITS', 'DIRECT', 'CONSUMPTION'));
