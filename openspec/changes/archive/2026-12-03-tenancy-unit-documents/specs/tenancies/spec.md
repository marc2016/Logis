## MODIFIED Requirements

### Requirement: Documents of a tenancy
Users with at least `EDITOR` SHALL be able to attach documents such as the rental contract to a tenancy (PDF or image), to download them and to delete them. `VIEWER`s MUST NOT see the documents. Every document SHALL have one of the categories „Mietvertrag“, „Übergabeprotokoll“, „Schriftverkehr“, „Nebenkostenabrechnung“ or „Sonstiges“, chosen when uploading and changeable later; the list SHALL be grouped by category in this order. A PDF of a utility statement SHALL get „Nebenkostenabrechnung“, and documents attached before categories existed SHALL count as „Sonstiges“, except utility statement PDFs. Images SHALL be shown as thumbnails that open in full size.

#### Scenario: Contract attached
- **WHEN** Anna attaches „Mietvertrag.pdf“ to a tenancy with the category „Mietvertrag“
- **THEN** the tenancy lists the file under „Mietvertrag“ and Anna can download it

#### Scenario: Handover photo
- **WHEN** Anna attaches a photo of the meter as „Übergabeprotokoll“
- **THEN** it is shown as a thumbnail under „Übergabeprotokoll“ and opens in full size when she taps it

#### Scenario: Change the category
- **WHEN** Anna changes the category of „Brief.pdf“ from „Sonstiges“ to „Schriftverkehr“
- **THEN** the file is listed under „Schriftverkehr“

#### Scenario: Existing documents
- **WHEN** the change is installed with a contract and a settled utility statement PDF attached before
- **THEN** the contract is listed under „Sonstiges“ and the PDF under „Nebenkostenabrechnung“
