## ADDED Requirements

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

## MODIFIED Requirements

### Requirement: Confirm an invoice
An editor SHALL choose a category for every position that is not a stay position. „Bestätigen“ SHALL create costs on the unit dated on the invoice date, with the provider as recipient and the PDF as receipt: one cost per matched booking for its stay positions, labelled „Reinigung <Zeitraum>“, one cost for the stay positions without booking, and one cost per category for the other positions. Amounts SHALL be gross: net plus VAT, rounded to cents so that the costs add up to the gross total exactly. Costs of a booking SHALL be linked to it, and the booking page SHALL show their sum. „Verwerfen“ SHALL discard an invoice without costs. „Wieder öffnen“ SHALL delete the costs of a confirmed invoice and make it „zu prüfen“ again.

#### Scenario: Confirm
- **WHEN** Anna confirms the October invoice with „Verwaltung“ for positions 1–2 and „Instandhaltung“ for position 3
- **THEN** „Haus Waldeck“ has a cost per stay booking, one „Verwaltung“ and one „Instandhaltung“ cost, together 487,19 €, each with the PDF, and the booking of 05.10.2026 shows its cleaning costs

#### Scenario: Reopen
- **WHEN** Anna reopens the confirmed invoice
- **THEN** its costs are deleted and the invoice is „zu prüfen“ again
