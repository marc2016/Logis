## ADDED Requirements

### Requirement: Occupants of a tenancy
A tenancy SHALL have an optional number of occupants, a whole number of at least 1. Users with at least `EDITOR` SHALL be able to set and change it when recording or changing the tenancy. The tenancy page SHALL show it.

#### Scenario: Two occupants
- **WHEN** Anna records the tenancy of Erika Musterfrau with 2 occupants
- **THEN** the tenancy page shows „2 Personen“

#### Scenario: Existing tenancy
- **WHEN** a tenancy was recorded before occupants existed
- **THEN** it shows no number of occupants until one is entered
