# Spec Delta

## ADDED Requirements

### Requirement: Colors of the app icon
The interface SHALL use the dark blue of the app icon as its primary color and its green only as an accent for entries that are done. Warnings and errors MUST keep their own colors, and a status MUST always be readable as text, not by color alone.

#### Scenario: Primary color
- **WHEN** a signed-in user opens „Buchungen“
- **THEN** the button „Buchung“ and the active entry in the sidebar use the dark blue of the icon

#### Scenario: Done entries
- **WHEN** the list shows a booking with the status „Abgerechnet“ and one with „Geplant“
- **THEN** only „Abgerechnet“ has a green background
