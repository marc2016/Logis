# file-viewing Specification

## Purpose

Lets users look at stored files right where they are listed: PDFs in the browser's own viewer and mails in a mail view with their attachments, instead of only downloading them.

## Requirements

### Requirement: Open a PDF
Tapping a PDF document SHALL open it in a new browser tab, shown by the browser itself. This SHALL hold for uploaded PDFs and for PDFs the system created, such as utility statements. Downloading the PDF SHALL stay possible. Who may open a document MUST be the same as who may download it.

#### Scenario: Open a rental contract
- **WHEN** Anna taps „Mietvertrag.pdf“ in the documents of a tenancy
- **THEN** the PDF opens in a new tab, and the document list still offers downloading it

#### Scenario: Open a utility statement
- **WHEN** Anna taps the PDF of a tenancy on a settled utility statement
- **THEN** „Nebenkostenabrechnung 2027“ opens in a new tab instead of being downloaded

#### Scenario: Without rights
- **WHEN** Bert, without a role on the owner, opens the address of the PDF
- **THEN** the system answers „Dokument nicht gefunden“

### Requirement: Upload a mail as a document
Every document owner that accepts uploads SHALL also accept a mail file (`.eml`) of at most 10 MB. A file SHALL count as a mail only if its content starts with mail headers and has a sender. Other files MUST be rejected with „Nur PDF-, Bild- oder E-Mail-Dateien bis 10 MB“.

#### Scenario: Attach a tenant's mail
- **WHEN** Anna uploads „Kuendigung.eml“ as „Schriftverkehr“ to a tenancy
- **THEN** the documents list it under „Schriftverkehr“

#### Scenario: Not a mail
- **WHEN** Anna uploads a Word file renamed to „Brief.eml“
- **THEN** the system rejects it with „Nur PDF-, Bild- oder E-Mail-Dateien bis 10 MB“

### Requirement: Open a mail
Tapping a mail document SHALL open the mail view in the app. It SHALL show the sender, the recipients, the date, the subject, the body and the attachments of the mail. This SHALL hold for uploaded mails and for mails the import stored on a booking. A mail that cannot be read SHALL show „Die E-Mail konnte nicht gelesen werden.“ and offer downloading the file.

#### Scenario: Imported booking mail
- **WHEN** Anna taps the mail the import stored on booking "250905"
- **THEN** the mail view shows its sender, date, subject and text without downloading the file

#### Scenario: Forwarded mail
- **WHEN** Anna opens a mail that forwards another mail as attachment
- **THEN** the mail view shows the forwarding mail and below it the forwarded mail with its sender, subject and text

#### Scenario: Broken mail file
- **WHEN** Anna opens a stored mail whose content cannot be read as a mail
- **THEN** the mail view shows „Die E-Mail konnte nicht gelesen werden.“ and a download

### Requirement: Safe mail body
The mail view SHALL show an HTML body formatted and otherwise the plain text. The shown body MUST NOT run scripts, submit forms or load content from other servers, such as tracking images. Images embedded in the mail itself SHALL be shown. Links SHALL open in a new tab.

#### Scenario: Formatted booking mail
- **WHEN** a mail has an HTML body with a table and an embedded logo
- **THEN** the mail view shows the table and the logo

#### Scenario: Script and tracking image
- **WHEN** a mail body contains a script and an image from another server
- **THEN** the script does not run and the image is not loaded

### Requirement: Mail attachments
The mail view SHALL list the attachments of the mail with name and size, including those of a forwarded mail inside it. Tapping a PDF or image (JPEG, PNG, WebP) SHALL open it in a new tab; any other attachment SHALL be downloaded. Only users who may open the mail MUST get its attachments.

#### Scenario: Invoice attached to a mail
- **WHEN** Anna taps „Rechnung.pdf“ in the attachments of a mail
- **THEN** the PDF opens in a new tab

#### Scenario: Other file type
- **WHEN** Anna taps „Daten.xlsx“ in the attachments of a mail
- **THEN** the file is downloaded

#### Scenario: Without rights
- **WHEN** Dieter, as `VIEWER` of the property, opens the address of an attachment of a booking mail
- **THEN** the system answers „Dokument nicht gefunden“
