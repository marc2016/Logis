# meters Specification

## Purpose

Meters of a property and its units (heating, hot water, cold water, electricity) with dated readings, as the basis for costs shared by consumption.

## Requirements


### Requirement: Meters
A user with at least `EDITOR` on a unit SHALL add a meter to it, and with `EDITOR` on the property a meter of the whole property. A meter SHALL have a kind („Heizung“, „Warmwasser“, „Kaltwasser“ or „Strom“), a meter number of at most 64 characters, a unit of measure („kWh“, „m³“ or „Einheiten“) and an optional note. A meter SHALL be archived instead of deleted once it has readings; archived meters stay visible with their readings but take no new readings. A meter without readings MAY be deleted.

#### Scenario: Meter of a flat
- **WHEN** Anna adds a „Warmwasser“ meter „WW-1001“ in „m³“ to „Whg. 1“
- **THEN** the section „Zähler“ lists it under „Whg. 1“

#### Scenario: Meter replaced
- **WHEN** Anna archives „WW-1001“ and adds „WW-2002“
- **THEN** both are listed, „WW-1001“ as archived and without „Ablesung erfassen“

### Requirement: Readings
A user with at least `EDITOR` on the meter's target SHALL record a reading with date and value (at most three decimals, not negative) and optionally a photo, and SHALL correct and delete readings. A meter MUST have at most one reading per day. A reading MUST NOT be lower than an earlier reading or higher than a later reading of the same meter; otherwise it MUST be rejected with „Der Zählerstand passt nicht zu den Ablesungen davor und danach.“

#### Scenario: Yearly reading
- **WHEN** „WW-1001“ has 12,500 m³ on 01.01.2027 and Anna records 48,250 m³ on 31.12.2027
- **THEN** the meter shows 48,250 m³ as last reading and a consumption of 35,750 m³ since the reading before

#### Scenario: Lower value
- **WHEN** Anna records 10,000 m³ on 31.12.2027
- **THEN** the system rejects it with „Der Zählerstand passt nicht zu den Ablesungen davor und danach.“

#### Scenario: Photo as proof
- **WHEN** Anna records a reading with a photo of the meter
- **THEN** the reading shows the photo as a thumbnail

### Requirement: Access to meters
Meters and readings of a unit MUST be visible exactly to users with an effective role on the unit, those of the property to users with a role on the property. Deleting the property SHALL delete its meters, readings and their photos.

#### Scenario: Viewer of one flat
- **WHEN** Dieter, who may only view „Whg. 2“, opens the property page
- **THEN** he sees the meters of „Whg. 2“ with their readings, but not those of „Whg. 1“ or of the property, and cannot record readings
