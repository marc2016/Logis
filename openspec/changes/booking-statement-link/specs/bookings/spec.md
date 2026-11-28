## MODIFIED Requirements

### Requirement: Booking page
Every booking SHALL open as a page of its own with an address containing the booking's id. The booking list, the calendar and the inbox SHALL open bookings there, and the browser's back button SHALL return to the previous view with its filters or year. Recording a new booking SHALL stay a dialog.

The page SHALL have a header with the most important details: guest name, period with the number of nights, unit, agency, expected rent, status and, if present, the marker „zu prüfen“ or the proposed change. A booking on a statement SHALL show „Abrechnung ansehen“ in the header, opening the statement page, whose back link SHALL return to the booking. The fields SHALL be editable on the page by users with at least `EDITOR`.

For users with at least `EDITOR`, the page SHALL show the booking's sources next to the data, one tab per source. Focusing or clicking a field with a location SHALL show its source and highlight the location. Clicking a highlighted location SHALL focus its field. On narrow screens the sources SHALL be a separate tab of the page. A booking that does not exist or is not visible MUST show „Buchung nicht gefunden“.

#### Scenario: Open from the list
- **WHEN** Anna clicks booking 250903 in the booking list filtered by „Haus Waldeck“
- **THEN** the booking page opens at its own address, and the back button returns to the list filtered by „Haus Waldeck“

#### Scenario: Check the arrival
- **WHEN** Anna clicks the arrival field of the imported booking 250903
- **THEN** the source panel shows the confirmation mail with „23.12.2026“ highlighted next to „Anreise“

#### Scenario: Shared address
- **WHEN** Anna opens the address of booking 250903 in a new browser tab
- **THEN** the same booking page appears

#### Scenario: Unknown booking
- **WHEN** Carla opens the address of a booking of a unit she has no role on
- **THEN** the page shows „Buchung nicht gefunden“

#### Scenario: From the booking to its statement
- **WHEN** Anna opens booking 250903, which is on the statement of Fewo & Meer for March 2027, and chooses „Abrechnung ansehen“
- **THEN** the statement page opens, and its back link returns to booking 250903

#### Scenario: Booking without statement
- **WHEN** Anna opens a planned booking
- **THEN** the header shows no „Abrechnung ansehen“

