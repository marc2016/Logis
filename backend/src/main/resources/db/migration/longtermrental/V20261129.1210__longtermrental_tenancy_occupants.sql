-- The number of persons living in the unit, for utility statements (change utility-cost-basis). Empty for existing
-- tenancies.
ALTER TABLE longtermrental.tenancies
    ADD COLUMN occupants SMALLINT CHECK (occupants >= 1);
