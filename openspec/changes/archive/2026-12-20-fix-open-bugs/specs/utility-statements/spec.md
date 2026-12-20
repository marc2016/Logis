# Spec Delta

## MODIFIED Requirements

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
