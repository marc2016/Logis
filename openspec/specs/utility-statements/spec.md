# utility-statements Specification

## Purpose

Utility statements of the long-term rental: the allocable costs of a property in a period, shared among its tenancies by their keys, set against the advance payments, frozen into a document for each tenant and an amount in the rent account.

## Requirements

### Requirement: Draft of a utility statement
A user with at least `EDITOR` on a property SHALL be able to start a utility statement for it with a period, by default the previous calendar year. The draft SHALL list the allocable costs of the property and its units dated in the period, with their keys, and one result per tenancy of a long-term unit of the property that overlaps the period. The draft SHALL always follow the current costs, units and tenancies, and SHALL name missing data that a key needs: a unit without living area for „nach Wohnfläche“, a tenancy without occupants for „nach Personen“.

#### Scenario: Draft for the previous year
- **WHEN** Anna starts a utility statement for „Haus Talblick“ in March 2028
- **THEN** its period is 01.01.2027 – 31.12.2027 and it lists the allocable costs of 2027 and the tenancies of 2027

#### Scenario: Missing area
- **WHEN** the property has a cost „nach Wohnfläche“ and „Whg. 2“ has no living area
- **THEN** the draft names „Whg. 2: Wohnfläche fehlt“ and cannot be settled

### Requirement: Distribution of costs
Each cost SHALL be shared by its key over the days of the period:
- „nach Wohnfläche“: in proportion to living area times days, over all units of the property;
- „nach Personen“: in proportion to occupants times days of the tenancies, a vacant day of a long-term unit and every day of a unit that is not let long-term counting as one person;
- „je Einheit gleich“: in proportion to days, each unit of the property counting once;
- „umlagefähig“ on a unit: to the tenancies of that unit in proportion to their days.
Days on which a long-term unit has no tenancy and units that are not let long-term SHALL be the owner's share. Shares SHALL be rounded to cents; the owner's share is the remainder.

#### Scenario: By area over a full year
- **WHEN** „Whg. 1“ has 60 m² and „Whg. 2“ 40 m², both rented all year, and the property tax is 1.000,00 „nach Wohnfläche“
- **THEN** the tenant of „Whg. 1“ bears 600,00 and the tenant of „Whg. 2“ 400,00

#### Scenario: Change of tenant
- **WHEN** „Whg. 2“ is rented to Max Mustermann until 30.06.2027 and empty afterwards
- **THEN** Max bears the share of „Whg. 2“ for 181 days, and the rest of its share is the owner's

#### Scenario: Direct cost
- **WHEN** the heating costs of „Whg. 2“ are 720,00 „umlagefähig“ on the unit and „Whg. 2“ is rented all year
- **THEN** its tenant bears 720,00 of them and the tenant of „Whg. 1“ nothing

#### Scenario: By occupants with a holiday flat
- **WHEN** „Whg. 1“ is rented all year to 2 persons, „Whg. 2“ to 1 person, the property also has a holiday flat, and water costs 300,00 „nach Personen“
- **THEN** the tenant of „Whg. 1“ bears 150,00, the tenant of „Whg. 2“ 75,00 and the owner 75,00

### Requirement: Result per tenancy
For each tenancy the statement SHALL show its share per cost, the total share, the advance payments for utilities due by the rent history in the period prorated by days, and the result: an additional payment when the share is higher, a credit when it is lower.

#### Scenario: Additional payment
- **WHEN** the share of Erika Musterfrau is 1.950,00 and her advance was 150,00 a month for the whole year
- **THEN** the result is an additional payment of 150,00

#### Scenario: Credit
- **WHEN** her share is 1.700,00
- **THEN** the result is a credit of 100,00

### Requirement: Settle and cancel
„Abrechnen“ SHALL freeze a draft without missing data: its costs, shares and results MUST no longer change with later edits. Each tenancy SHALL get a PDF „Nebenkostenabrechnung <Zeitraum>“ as a document, listing the costs with their keys and the tenant's share, the advances and the result. „Stornieren“ SHALL undo a settled statement: its rent account entries and PDFs are removed and it becomes a draft again. A draft SHALL be deletable. Only one statement per property MUST cover a given day.

#### Scenario: Settle
- **WHEN** Anna settles the statement of „Haus Talblick“ for 2027
- **THEN** each tenancy has the PDF „Nebenkostenabrechnung 2027“, and a cost changed afterwards does not change the settled statement

#### Scenario: Overlapping period
- **WHEN** Anna starts a second statement for „Haus Talblick“ from 01.07.2027
- **THEN** it is rejected with „Für diesen Zeitraum gibt es bereits eine Nebenkostenabrechnung“

### Requirement: Access to utility statements
Utility statements MUST be visible exactly to users with an effective role on the property. Only users with at least `EDITOR` on the property SHALL start, settle, cancel and send them. A user who sees only one unit SHALL see the results of that unit's tenancies only.

#### Scenario: Viewer of one unit
- **WHEN** Carla, with a role on „Whg. 2“ only, opens the statement
- **THEN** she sees the costs and the result of the tenancy of „Whg. 2“, but not that of „Whg. 1“

### Requirement: Send the statement to the tenants
On a settled statement, a user with at least `EDITOR` on the property SHALL send the PDF of a tenancy with „An Mieter senden“, or of every tenancy with „Alle senden“. The mail SHALL go to every tenant of the tenancy with an e-mail address, with a copy to the sender's own address if they have one, carry the PDF as attachment and name the period and the result. The statement SHALL show per tenancy when and to which addresses it was last sent, and tenants without an address. A tenancy without any tenant address MUST NOT be sent and SHALL be named. Without an outgoing mail server sending MUST fail with „Für den Versand bitte zuerst den Mailserver einrichten.“ Sending again SHALL be possible.

#### Scenario: Send to all
- **WHEN** Anna chooses „Alle senden“ on the settled statement 2027 of „Haus Talblick“, and Erika Musterfrau has the address „erika@example.org“
- **THEN** „erika@example.org“ receives „Nebenkostenabrechnung 2027“ with the PDF attached, Anna receives a copy, and the statement shows it as sent with date and address

#### Scenario: Tenant without address
- **WHEN** the tenancy of Max Mustermann has no tenant address and Anna chooses „Alle senden“
- **THEN** the other tenancies are sent, and the statement names „Max Mustermann: keine E-Mail-Adresse“

#### Scenario: Draft
- **WHEN** the statement is still a draft
- **THEN** it offers no sending

### Requirement: Costs by consumption
A cost „nach Verbrauch“ SHALL be shared in two parts: its base share by living area as „nach Wohnfläche“, the rest in proportion to consumption of the meter kind. The consumption of a unit SHALL be the sum over its meters of that kind, archived ones included, between the reading at the start and the reading at the end of the period; a reading counts for a boundary if it lies within 31 days of it. A tenancy that covers the unit's whole period SHALL bear the unit's consumption. For a tenancy that starts or ends within the period, readings on its first and last day SHALL give its own consumption; without them the unit's consumption SHALL be split by days, and the statement SHALL name this as a hint. Consumption of vacant days and of units not let long-term SHALL be the owner's share. The draft SHALL name as missing data a long-term unit with a tenancy that has no meter of the kind, or no reading near a boundary.

#### Scenario: Hot water by consumption
- **WHEN** the hot water costs are 1.000,00 „nach Verbrauch“ with 30 % base share, „Whg. 1“ (60 m²) used 30 m³ and „Whg. 2“ (40 m²) 10 m³, both rented all year
- **THEN** the tenant of „Whg. 1“ bears 180,00 + 525,00 = 705,00 and the tenant of „Whg. 2“ 120,00 + 175,00 = 295,00

#### Scenario: Move-out reading
- **WHEN** Max moves out of „Whg. 2“ on 30.06.2027, its meter was read on 30.06.2027, and „Whg. 2“ stays empty
- **THEN** Max bears the consumption up to 30.06.2027, and the consumption after it is the owner's

#### Scenario: No move-out reading
- **WHEN** there is no reading on 30.06.2027
- **THEN** the consumption of „Whg. 2“ is split by days, and the statement names „Whg. 2: Verbrauch Warmwasser nach Tagen aufgeteilt“

#### Scenario: Missing reading
- **WHEN** the hot water meter of „Whg. 1“ has no reading near 31.12.2027
- **THEN** the draft names „Whg. 1: Ablesung Warmwasser zum 31.12.2027 fehlt“ and cannot be settled
