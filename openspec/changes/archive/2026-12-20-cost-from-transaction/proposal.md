# Proposal

Issue: #9

## Why

Property tax, building insurance or the utilities of a holiday home are often paid from an account and recorded as transactions attributed to the property. They show under „Zugeordnete Buchungen“ but are missing from income, expenses and result unless they are entered a second time as a cost.

## What Changes

- „Als Kosten übernehmen“ on an attributed expense on the property page creates a cost from it: date, amount, expense category, counterparty and purpose, on the property or the unit the transaction is attributed to, with the allocation suggested for the category.
- The cost remembers its transaction; a transaction becomes at most one cost. The row then shows „in Kosten“ instead of the action.
- Attributed transactions still do not count in the result by themselves.

## Capabilities

### New Capabilities

### Modified Capabilities
- `property-finances`: costs can be taken over from attributed transactions.

## Impact

- Migration `V20261220.0600__core_cost_from_transaction.sql`: nullable `transaction_id` on `core.property_costs` with a partial unique index. Existing costs keep their data and have no transaction.
- Backend: `TransactionAttributions.attributedTo` (ledger API), `PropertyCostService.createFromTransaction`, two endpoints on `PropertyCostController`.
- Frontend: row action on the property page (`TransactionTable.rowAction`), `useTakenTransactions`.
- e2e: `properties.spec.ts`.
