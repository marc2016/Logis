# Spec Delta

## ADDED Requirements

### Requirement: Cost from a transaction
A user with at least `EDITOR` on the target SHALL be able to take over an expense transaction attributed to the property or to one of its units as a cost („Als Kosten übernehmen“). The cost SHALL get the transaction's date, the amount without sign, its category if it is a selectable expense category, its counterparty and its purpose as note, the same property or unit, and the allocation suggested for the category. A transaction MUST become at most one cost; a second attempt SHALL be rejected with „Diese Transaktion ist bereits als Kosten erfasst.“. Income, transfers and transactions managed by a module MUST NOT be taken over. Deleting the transaction MUST NOT delete the cost. The list of attributed transactions SHALL mark the ones already taken over with „in Kosten“.

#### Scenario: Property tax paid from the account
- **WHEN** Anna takes over the transaction „Grundsteuer Q3“ of -182,40 attributed to „Haus Waldeck“
- **THEN** „Haus Waldeck“ has a cost of 182,40 on that day, the finance overview counts it as an expense, and the transaction shows „in Kosten“

#### Scenario: Taken over twice
- **WHEN** Anna takes over the same transaction again
- **THEN** the system rejects this with „Diese Transaktion ist bereits als Kosten erfasst.“

#### Scenario: Income
- **WHEN** Anna tries to take over a payment of 95,00 attributed to the property
- **THEN** the system rejects this with „Nur Ausgaben können als Kosten übernommen werden.“

## MODIFIED Requirements

### Requirement: Finance overview
The property page SHALL show, for a year, per month and in total: income, expenses and result (income − expenses), from costs and contributed items. It SHALL list all items of the year, filterable by unit and kind and sortable by date, amount, unit and label. Transactions attributed to the property MUST NOT count in the result; they count only once taken over as a cost.

#### Scenario: November at the holiday home
- **WHEN** November 2026 has the settled booking above and the repair of 320.00
- **THEN** the overview shows for November an income of 248.58, expenses of 417.29 and a result of -168.71
