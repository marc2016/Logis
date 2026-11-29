## ADDED Requirements

### Requirement: Allocation of costs
Every cost SHALL have an allocation. A cost on the property SHALL be „nicht umlagefähig“, „nach Wohnfläche“, „nach Personen“ or „je Einheit gleich“. A cost on a unit SHALL be „nicht umlagefähig“ or „umlagefähig“, meaning it is charged in full to the tenancy of that unit. A new cost SHALL suggest the allocation of the latest cost with the same category on the same property, else „nicht umlagefähig“. The list of costs SHALL show each cost's allocation. Costs recorded before allocations existed MUST be „nicht umlagefähig“.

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
