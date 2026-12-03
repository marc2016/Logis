## ADDED Requirements

### Requirement: Documents of a unit
The property page SHALL show a section „Dokumente“ with the documents of each unit, such as condition photos, meter readings or floor plans (PDF or image), for multi-unit properties per chosen unit. Documents SHALL have one of the categories „Zustandsfotos“, „Zählerstände“, „Pläne“ or „Sonstiges“ and be grouped by them; images SHALL be shown as thumbnails. Users with any role on the unit SHALL see and download them; users with at least `EDITOR` on the unit SHALL upload, recategorize and delete them. Deleting the property SHALL delete the documents of its units.

#### Scenario: Floor plan of a flat
- **WHEN** Anna uploads „Grundriss.pdf“ as „Pläne“ for „Whg. 2“ of "Haus Talblick"
- **THEN** the section „Dokumente“ lists it under „Pläne“ when „Whg. 2“ is chosen

#### Scenario: Viewer of the unit
- **WHEN** Dieter, who may only view „Whg. 2“, opens the property page
- **THEN** he sees and downloads its documents but cannot upload or delete any

#### Scenario: Unit of another property
- **WHEN** Bert, without a role on "Haus Talblick", asks for the documents of „Whg. 2“
- **THEN** the system answers „Dokument nicht gefunden“
