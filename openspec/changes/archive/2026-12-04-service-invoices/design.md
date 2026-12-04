# Design

## Context

See proposal.md. Mails reach `MailHandler`s in order; `BookingMailHandler` asks `StatementMailImport` first (rules only, PDF read with PDFBox). Costs live in core (`PropertyCost`, package-private service); modules reach core through named interfaces. Documents are stored per owner type.

## Goals / Non-Goals

**Goals:** one reliable reader for the position-table layout, a review before anything is booked, costs per booking.

**Non-Goals:** other invoice layouts, the AI, paying invoices, credit notes, VAT accounting (amounts are gross).

## Decisions

### D1: Recognition

`ServiceInvoiceReader` (pure) reads the PDF text (PDFBox, sorted by position) and accepts it only with „Rechnungs-Nr.“, „Datum“, a header line with „Pos.“, „Bezeichnung“ and „Gesamtpreis“, „Summe“, „Mehrwertsteuer“ (rate in %) and „Gesamtbetrag“. A position starts with a number, a quantity, an optional unit and article number, the description and two amounts; following lines without amounts continue the description, also across a page break. `ServiceInvoiceImport` runs in `BookingMailHandler` after the statement import and before booking recognition: rules only.

### D2: Tables

`vacationrental.service_providers` (`owner_user_id`, `name`, `unit_id` nullable), `service_invoices` (`provider_id`, `unit_id`, `invoice_number` unique per provider, `invoice_date`, `net`, `vat_rate`, `gross`, `state` OPEN/CONFIRMED/DISCARDED, `sum_differs`, `version`), `service_invoice_positions` (`position`, `quantity`, `description`, `net`, `stay_from`, `stay_to`, `category_id`), `service_invoice_costs` (`invoice_id`, `cost_id`, `booking_id` nullable). Mail and PDF are documents of owner type `vacationrental.invoice`.

### D3: Costs through core

`PropertyCosts` (public, named interface `realestate`): `createForUnit(userId, unitId, date, amount, categoryId, counterparty, note)` with the usual access check and `delete(userId, costId)`; receipts via `Documents.store` with the cost's owner type `realestate.cost`. Gross per cost: `net × (1 + rate)`, rounded; the rounding difference to the gross total goes to the largest cost.

### D4: Matching

Stay periods are matched on the invoice's unit by exact arrival and departure, not cancelled, guest bookings only. Bookings without a stay: departure in the invoiced month (D-rule in the spec), guest bookings not cancelled.

### D5: Frontend

Page „Rechnungen“ in vacation rental: list with state; detail with header (provider, number, date, totals, „Summe weicht ab“), unit select when needed, positions grouped as „Aufenthalte“ (with booking link or „kein Aufenthalt in Logis“) and „Weitere Positionen“ (category select), the matching notes, and „Bestätigen“, „Verwerfen“, „Wieder öffnen“. The booking page shows „Kosten“ with the sum and link to the invoice.

## Risks / Trade-offs

- [Layout changes at the provider] → the reader refuses and the mail stays a normal inbox mail; tests pin the layout with an invented PDF.
- [Real names in code] → nothing provider-specific in code or tests; tests build PDFs with invented values.

## Migration Plan

New tables only.
