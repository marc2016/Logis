-- Change cost-from-transaction: a property cost can be taken over from a transaction attributed to the property.
-- Additive only: existing costs keep all their data and have no transaction.
ALTER TABLE core.property_costs
    ADD COLUMN transaction_id BIGINT;

-- A transaction becomes at most one cost.
CREATE UNIQUE INDEX property_costs_transaction_uq ON core.property_costs (transaction_id) WHERE transaction_id IS NOT NULL;
