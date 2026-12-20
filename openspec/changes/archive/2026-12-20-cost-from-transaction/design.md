# Design

## Decisions

### D1: A cost, not a counted transaction
Marc chose on 2026-12-20 to take transactions over as costs instead of counting expense transactions in the result. Costs stay the one source for the result and the utility statements, so nothing counts twice and module items (rent payments, statement payouts) need no exceptions.

### D2: What is taken over
Only expenses (negative amount) that are not a transfer and not managed by a module, attributed to the property itself or to a unit the user can see. The user needs `EDITOR` on the target, as for recording a cost. The category is kept only if it is a selectable expense category. Counterparty and purpose are cut to the cost's limits. The allocation is the suggestion for the category and target, else „nicht umlagefähig“; the user can change it afterwards like any cost.

### D3: Link
`property_costs.transaction_id` with a partial unique index; no foreign key, like `rent_payments.transaction_id`, so deleting the transaction keeps the cost. A second take-over answers 409 „Diese Transaktion ist bereits als Kosten erfasst.“, also when two requests race (the index decides).

### D4: UI
`TransactionTable` gets an optional `rowAction`. The property page passes an icon button „Als Kosten übernehmen“ for rows the user may take over, and „in Kosten“ for rows already taken (`GET /api/properties/{id}/costs/taken-transactions`).
