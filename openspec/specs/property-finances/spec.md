# property-finances Specification

## Purpose

Property finances show on each property what it earns and what it costs: costs recorded directly on the property or its units, items contributed by modules such as vacation rental statements, and the resulting income, expenses and result per month and year. They work without bank accounts and can later be linked to bank transactions.

## Requirements

### Requirement: Record a cost
A user with at least `EDITOR` on a property, or as effective role on one of its units, SHALL be able to record a cost on it with date, amount, and optionally category, counterparty and note. The amount MUST be positive, have at most two decimal places and not exceed 999,999,999.99. Only active expense categories MUST be selectable. No account MUST be required.

#### Scenario: Repair invoice
- **WHEN** Anna records a cost of 320.00 on 2026-11-12 on "Haus Waldeck" with category "Reparatur" and counterparty "Handwerker Meyer"
- **THEN** the cost appears in the property's finances as an expense of 320.00 in November

#### Scenario: Viewer may not record
- **WHEN** Dieter, as `VIEWER` of the property, tries to record a cost
- **THEN** the system responds with HTTP 403

### Requirement: Edit and delete a cost
A user with at least `EDITOR` on the cost's target SHALL be able to change and delete it. Concurrent changes MUST be detected, and the second change MUST be rejected with „Die Kosten wurden inzwischen geändert“.

#### Scenario: Correct the amount
- **WHEN** Anna changes the cost from 320.00 to 340.00
- **THEN** November's expenses rise by 20.00

### Requirement: Receipts on costs
A user with at least `EDITOR` on the cost's target SHALL be able to attach receipts to a cost, download them and delete them. The same file rules as for booking documents MUST apply. Deleting a cost MUST delete its receipts.

#### Scenario: Attach an invoice
- **WHEN** Anna attaches the PDF invoice to the repair cost
- **THEN** the cost shows the receipt, and Anna can download it

### Requirement: Contributed items
Modules SHALL be able to contribute income and expense items to a property's finances, each with date, unit, label and amount. The vacation rental module MUST contribute, per statement line, the gross as income and the commission and cleaning as expenses, dated on the statement date. Planned bookings MUST NOT contribute. The long-term rental module MUST contribute each rent payment as income labelled „Miete“ with the tenants' names, dated on the payment date. Items of a disabled module MUST NOT appear.

#### Scenario: Settled booking on the property
- **WHEN** booking "250905" is on a statement dated 2026-11-30 with gross 248.58, commission 37.29 and cleaning 60.00
- **THEN** the property's finances show in November an income of 248.58 and expenses of 37.29 („Provision“) and 60.00 („Reinigung“)

#### Scenario: Rent payment on the property
- **WHEN** a rent payment of 800,00 dated 3 April 2027 is recorded for the tenancy of Erika Musterfrau in „Whg. 1“
- **THEN** the property's finances show in April an income of 800,00 („Miete Erika Musterfrau“) for „Whg. 1“, and the payment's transaction does not count a second time

### Requirement: Finance overview
The property page SHALL show, for a year, per month and in total: income, expenses and result (income − expenses), from costs and contributed items. It SHALL list all items of the year, filterable by unit and kind and sortable by date, amount, unit and label. Transactions attributed to the property MUST NOT count in the result; they count only once taken over as a cost.

#### Scenario: November at the holiday home
- **WHEN** November 2026 has the settled booking above and the repair of 320.00
- **THEN** the overview shows for November an income of 248.58, expenses of 417.29 and a result of -168.71

### Requirement: Visibility of finance items
Items of a unit MUST be visible to users with an effective role on that unit. Items on the property itself MUST be visible only to users with a role on the property. Users without either MUST receive HTTP 404 for the property's finances.

#### Scenario: Unit-only user
- **WHEN** Carla, as `EDITOR` of "Whg. 2" only, opens the finances of its property
- **THEN** they see the items of "Whg. 2" only, and the totals cover only those

### Requirement: Allocation of costs
Every cost SHALL have an allocation. A cost on the property SHALL be „nicht umlagefähig“, „nach Wohnfläche“, „nach Personen“, „je Einheit gleich“ or „nach Verbrauch“. A cost „nach Verbrauch“ SHALL name a meter kind („Heizung“, „Warmwasser“, „Kaltwasser“ or „Strom“) and a base share in percent, by default 30 for heating and hot water and 0 otherwise; for heating and hot water the base share MUST be between 30 and 50, otherwise between 0 and 100. A cost on a unit SHALL be „nicht umlagefähig“ or „umlagefähig“, meaning it is charged in full to the tenancy of that unit. A new cost SHALL suggest the allocation of the latest cost with the same category on the same property, else „nicht umlagefähig“. The list of costs SHALL show each cost's allocation. Costs recorded before allocations existed MUST be „nicht umlagefähig“.

#### Scenario: Property tax by area
- **WHEN** Anna records the property tax of „Haus Talblick“ on the property with „nach Wohnfläche“
- **THEN** the cost shows „nach Wohnfläche“

#### Scenario: Heating of one flat
- **WHEN** Anna records the heating costs of „Whg. 2“ from the metering company's statement on the unit „Whg. 2“ as „umlagefähig“
- **THEN** the cost shows „umlagefähig“ and belongs to „Whg. 2“ only

#### Scenario: Suggestion
- **WHEN** Anna records another cost with the category of the property tax on „Haus Talblick“
- **THEN** „nach Wohnfläche“ is preselected

#### Scenario: Unit allocation on the property
- **WHEN** Anna tries to save a cost on the property as „umlagefähig“
- **THEN** it is rejected, as a cost on the property needs a key

#### Scenario: Heating by consumption
- **WHEN** Anna records the heating costs of „Haus Talblick“ on the property „nach Verbrauch“ with „Heizung“ and 20 % base share
- **THEN** it is rejected with „Bei Heizung und Warmwasser liegt der Grundanteil zwischen 30 und 50 %.“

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
