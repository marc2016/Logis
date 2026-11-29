# Design

## Context

`BookingView` already carries `statementId`. The statement page reads `location.state.back` for its back link and labels it with `backLabel` (`BookingPage.paths.ts`); booking pages are opened the same way from lists.

## Goals / Non-Goals

**Goals:** one click from a settled booking to its statement and back.

**Non-Goals:** showing provider or date of the statement in the booking header (would need more data from the API); a link in the booking list.

## Decisions

### D1: A link in the header

„Abrechnung ansehen“ is a `Link` to `statementPath(statementId)` with `state={backTo(location)}`, placed after the expected rent in the list „Wichtige Angaben“, only when `statementId` is set. A link rather than a button: it is navigation and can be opened in a new tab.

### D2: Back label of the statement page

`backLabel` must name a booking page as „Zurück zur Buchung“. If it does not yet, it learns the booking path pattern.

## Risks / Trade-offs

- [The statement was deleted meanwhile] → `statementId` is cleared with it, so the link disappears on the next load.
