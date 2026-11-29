## ADDED Requirements

### Requirement: Living area of units
A unit SHALL have an optional living area in square metres with up to two decimals, greater than zero. Users who may change the unit SHALL be able to set, change and clear it. The property page SHALL show it with each unit.

#### Scenario: Set the living area
- **WHEN** Anna sets the living area of „Whg. 1“ to 62,5 m²
- **THEN** the property page shows „62,5 m²“ for „Whg. 1“

#### Scenario: Invalid area
- **WHEN** Anna enters 0 m²
- **THEN** the change is rejected with „Bitte eine Wohnfläche größer als 0 angeben.“
