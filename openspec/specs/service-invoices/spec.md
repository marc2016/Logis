# service-invoices Specification

## Purpose

Invoices of service providers of a holiday home (caretaker, cleaning) read from mails, reviewed, turned into costs of the unit and matched with its bookings.

## Requirements

### Requirement: Recognise service invoices
A fetched mail with a PDF that contains a „Rechnungs-Nr.“, an invoice date, a table of positions with „Pos.“, „Bezeichnung“ and „Gesamtpreis“, „Summe“, a VAT line and „Gesamtbetrag“ SHALL be recognised as a service invoice by rules only; neither mail nor PDF MUST be sent to the AI. The provider SHALL be the sender's display name. The invoice SHALL keep number, date, positions (quantity, description, net amount), net sum, VAT rate and gross total, and the mail and PDF as documents. An invoice whose positions do not add up to the sum MUST still be kept and marked „Summe weicht ab“. The same provider and invoice number MUST NOT create a second invoice. The inbox SHALL show „Rechnung erfasst“.

#### Scenario: Monthly invoice
- **WHEN** the mail „Rechnung Nr. 4711“ from „Hausservice Beispiel“ with a PDF of 7 positions, 409,40 € net, 19 % VAT and 487,19 € gross arrives
- **THEN** an invoice „zu prüfen“ of „Hausservice Beispiel“ with these 7 positions and totals exists, and the inbox shows „Rechnung erfasst“

#### Scenario: Same invoice again
- **WHEN** the same mail is fetched a second time
- **THEN** no second invoice is created

### Requirement: Unit of an invoice
An invoice SHALL belong to the unit of the provider's last confirmed invoice of the same owner. Without one, the invoice SHALL ask for the unit; the chosen unit SHALL be remembered for the provider. Only users with at least `EDITOR` on the unit SHALL see and review its invoices.

#### Scenario: First invoice of a provider
- **WHEN** the first invoice of „Hausservice Beispiel“ arrives
- **THEN** it shows „Einheit wählen“, and after Anna chooses „Haus Waldeck“ the next invoice of the provider belongs to „Haus Waldeck“

### Requirement: Stays and bookings
A position whose description names a period „v. TT.MM.JJ - TT.MM.JJJJ“ (two- or four-digit years) SHALL be a stay position and SHALL be matched to the booking of the unit with exactly that arrival and departure that is not cancelled. The invoice SHALL name stay positions without such a booking as „kein Aufenthalt in Logis“, and bookings of the unit with departure in the invoiced month and no stay position as „ohne Reinigung in dieser Rechnung“. The invoiced month is the month before the invoice date if that date is the last day of a month or in the first ten days of the next month, else the month of the invoice date.

#### Scenario: Stay matched
- **WHEN** positions 4 and 5 name „v. 05.10.26 - 08.10.2026“ and „Haus Waldeck“ has a booking from 05.10.2026 to 08.10.2026
- **THEN** both positions belong to that booking

#### Scenario: Stay without booking
- **WHEN** a position names „v. 27.10.26 - 03.11.2026“ and there is no such booking
- **THEN** the invoice names „27.10.2026 – 03.11.2026: kein Aufenthalt in Logis“

#### Scenario: Booking without cleaning
- **WHEN** „Haus Waldeck“ has a booking from 20.10.2026 to 22.10.2026 and the October invoice names no stay with that period
- **THEN** the invoice names „20.10.2026 – 22.10.2026: ohne Reinigung in dieser Rechnung“

### Requirement: Confirm an invoice
An editor SHALL choose a category for every position that is not a stay position. „Bestätigen“ SHALL create costs on the unit dated on the invoice date, with the provider as recipient and the PDF as receipt: one cost per matched booking for its stay positions, labelled „Reinigung <Zeitraum>“, one cost for the stay positions without booking, and one cost per category for the other positions. Amounts SHALL be gross: net plus VAT, rounded to cents so that the costs add up to the gross total exactly. Costs of a booking SHALL be linked to it, and the booking page SHALL show their sum. „Verwerfen“ SHALL discard an invoice without costs. „Wieder öffnen“ SHALL delete the costs of a confirmed invoice and make it „zu prüfen“ again.

#### Scenario: Confirm
- **WHEN** Anna confirms the October invoice with „Verwaltung“ for positions 1–2 and „Instandhaltung“ for position 3
- **THEN** „Haus Waldeck“ has a cost per stay booking, one „Verwaltung“ and one „Instandhaltung“ cost, together 487,19 €, each with the PDF, and the booking of 05.10.2026 shows its cleaning costs

#### Scenario: Reopen
- **WHEN** Anna reopens the confirmed invoice
- **THEN** its costs are deleted and the invoice is „zu prüfen“ again

### Requirement: Suggest categories
For an invoice „zu prüfen“, every position that is not a stay position and has no category SHALL get a suggested category: from the provider's confirmed invoices on units the user may edit, by the same or else a similar description, the newest first; else from keywords in the description. Only expense categories that can be chosen MUST be suggested. Without a match there SHALL be no suggestion. Neither descriptions nor invoices MUST be sent to the AI.

#### Scenario: First invoice of a provider
- **WHEN** the first invoice of „Hausservice Beispiel“ has the positions „Mülltonnen anteilig“ and „Türschloss ersetzt“
- **THEN** „Nebenkosten“ and „Instandhaltung“ are suggested

#### Scenario: Similar description in an earlier invoice
- **WHEN** Anna confirmed „Hecke geschnitten“ with „Gebühren“ and a later invoice names „Hecke geschnitten Oktober 2026“
- **THEN** „Gebühren“ is suggested

#### Scenario: Archived category
- **WHEN** the category of an earlier invoice has been archived
- **THEN** it is not suggested

#### Scenario: Nothing recognised
- **WHEN** a position matches no earlier position and no keyword
- **THEN** it has no suggestion and asks for a category

### Requirement: Show suggestions and missing categories
The invoice page SHALL fill in suggested categories and mark them „Vorschlag“ until the user chooses another one. Costs MUST NOT be created before „Bestätigen“. While positions have no category, „Bestätigen“ SHALL be disabled and the page SHALL name their number, for example „Noch 2 Positionen ohne Kategorie“.

#### Scenario: One position left
- **WHEN** all positions but one have a chosen or suggested category
- **THEN** the page shows „Noch 1 Position ohne Kategorie“, and after a category is chosen the hint is gone and „Bestätigen“ can be used

#### Scenario: Change a suggestion
- **WHEN** Anna chooses another category than the suggested one
- **THEN** the mark „Vorschlag“ is gone and confirming uses her category
