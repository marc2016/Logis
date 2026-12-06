# Spec Delta

## ADDED Requirements

### Requirement: Original of a source
The source view of a booking SHALL offer „Original öffnen“ for the selected source. It SHALL open the mail document the source belongs to in the mail view, with its body, its attachments and „Als .eml herunterladen“, without leaving the booking. The original MUST be available only to users who can see the source; for other users the mail document MUST stay unreachable (HTTP 404), as booking documents are.

#### Scenario: Open the confirmation from its source
- **WHEN** Anna, as `EDITOR`, opens booking 250903 and clicks „Original öffnen“ on the source „Fewo & Meer Buchungsbestätigung“
- **THEN** the mail view shows the confirmation with its subject, sender and body, and closing it returns to the booking with the source still selected

#### Scenario: Several sources
- **WHEN** booking 250905 has a confirmation and a change mail as sources and Anna selects the change mail and clicks „Original öffnen“
- **THEN** the mail view shows the change mail, not the confirmation

#### Scenario: Viewer
- **WHEN** Dieter, as `VIEWER` of the property, opens booking 250903
- **THEN** there is no source and no „Original öffnen“, and requesting the mail of the source's document returns HTTP 404
