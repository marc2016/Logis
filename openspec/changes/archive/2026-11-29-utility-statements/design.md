# Design

## Context

See proposal.md. Depends on `utility-cost-basis` (living area, occupants, allocation of costs). Costs are in `core.property_costs` and reach the module only through a core interface; the rent account is computed by `RentLedger` from rent terms and payments; PDFBox is a dependency since `statement-mails`; documents of tenancies use the owner type `longtermrental.tenancy`.

## Goals / Non-Goals

**Goals:** a correct, traceable statement per tenant with as little typing as possible; frozen once settled.

**Non-Goals:** HeizkostenV split (base/consumption), meter readings, sending by mail, partial corrections of a settled statement.

## Decisions

### D1: Costs through a core interface

`core/realestate` exposes `AllocableCosts.of(propertyId, from, to)` (named interface) returning id, date, amount, category name, allocation and unit of each allocable cost. The module does not read core tables.

### D2: Tables

`longtermrental.utility_statements` (`id`, `property_id`, `period_from`, `period_to`, `state` DRAFT/SETTLED, `settled_on`, `version`); `utility_statement_costs` (frozen cost lines on settling); `utility_statement_results` (frozen per tenancy: share, advances, result, document id). A draft stores only the header; its lines and results are computed on read. An exclusion constraint prevents overlapping periods per property.

### D3: Calculation

`UtilityCalculation` (pure, unit tested) takes the period, the costs, the long-term units with area, the tenancies with occupants, periods and rent terms. Weights per key are summed over days (`area × days`, `occupants × days`, `days`); each tenancy's share is `amount × weight / total weight` including the vacant days' weight, rounded `HALF_UP`; the owner's share is the remainder, so rounding never loses a cent. Units not let long-term count in „nach Wohnfläche“ and „je Einheit gleich“ as the owner's share; for „nach Personen“ a vacant day of a long-term unit weighs like one person. Advances: the utilities advance item of the term valid in each month, prorated by the days of the month inside both the period and the tenancy, exactly as `RentLedger` prorates rent, so advances match the rent account.

### D4: Rent account entries

`RentLedger` gets a list of one-off entries (date, label, due or paid amount). A result enters as due (additional payment) or as paid (credit) on `settled_on`; allocation and arrears follow unchanged.

### D5: PDF

`UtilityStatementPdf` writes A4 portrait with PDFBox: landlord (legal entity), tenant names and unit, period, a table of costs (category, total, key, tenant's share), advances, result, and the note „Einwendungen sind innerhalb von 12 Monaten nach Zugang möglich“. Stored as a document of the tenancy on settling, removed on cancelling.

### D6: Frontend

Navigation entry „Nebenkostenabrechnungen“; list per property and period; statement page with costs, a table of results per tenancy, missing data with links to fix them, and „Abrechnen“ / „Stornieren“. The rent account shows the entries with their label.

## Risks / Trade-offs

- [Legal details of utility statements are wide] → The PDF states the facts the law requires (period, total costs, key, share, advances); special rules (heating, minimum content per case law) stay with the owner.
- [Rounding over many tenancies] → owner's share is the remainder; each tenant's share rounded once.
- [Costs edited after settling] → frozen copies keep the settled numbers; the draft of a later period is unaffected.

## Migration Plan

New tables only; nothing existing changes. Rollback drops nothing; older versions ignore the tables.
