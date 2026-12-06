# Spec Delta

## MODIFIED Requirements

### Requirement: Booking documents
A user with at least `EDITOR` on the unit SHALL be able to attach documents to a booking, download them and delete them one by one. Only PDF, JPEG, PNG, WebP, HEIC and mail (`.eml`) files of at most 10 MB MUST be accepted. Documents MUST be visible only to users with at least `EDITOR`. Deleting the guest data MUST NOT delete documents. Deleting the booking MUST delete them.

#### Scenario: Attach the confirmation
- **WHEN** Anna attaches a screenshot of the provider's confirmation to booking "250905"
- **THEN** the booking lists the document with its name, and Anna can download it

#### Scenario: Wrong file type or too large
- **WHEN** Anna tries to attach a 12 MB PDF or a Word file
- **THEN** the system rejects this with the message „Nur PDF-, Bild- oder E-Mail-Dateien bis 10 MB“

#### Scenario: Viewer and documents
- **WHEN** Dieter, as `VIEWER` of the property, opens a booking with a document
- **THEN** they see no documents, and downloading one by its address returns HTTP 404
