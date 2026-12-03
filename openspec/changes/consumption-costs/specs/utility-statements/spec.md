## ADDED Requirements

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
