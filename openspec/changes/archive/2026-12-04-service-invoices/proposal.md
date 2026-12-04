# Proposal

## Why

The caretaker of a holiday home sends a monthly invoice by mail with a PDF: a fixed management fee, waste, single jobs, and a starter pack plus final cleaning for every guest stay. Today the owner types these as costs by hand, cannot see what a stay cost, and does not notice when a stay was charged that is not in Logis or a booking was not cleaned.

## What Changes

- **Recognise service invoices** in the inbox by their PDF: a table of positions with „Pos.“, „Bezeichnung“ and „Gesamtpreis“, a „Rechnungs-Nr.“, a date, „Summe“, VAT and „Gesamtbetrag“. Rules only, never the AI. The mail and its PDF are kept with the invoice.
- **Invoice to review** („zu prüfen“): positions with amounts; positions naming a stay („… v. 05.10.26 - 08.10.2026“) are matched to the booking of the unit with that period. The unit comes from the provider's last invoice; a provider's first invoice asks for the unit once.
- **Matching with bookings:** the invoice names stays it charges without a booking in Logis, and bookings that departed in the invoiced month without a stay position.
- **Confirm:** creates costs on the unit, split by kind: one cost per booking for its stay positions („Reinigung“), and one cost per category for the other positions; amounts gross including VAT, the PDF as receipt of every cost. Categories are chosen per position and suggested from the provider's last invoice. Stay costs are linked to their booking, and the booking page shows them.
- „Verwerfen“ discards an invoice without costs; a confirmed invoice can be reopened, which deletes its costs.

## Capabilities

### New Capabilities

- `service-invoices`: invoices of service providers from mails, review, costs and matching with bookings.

### Modified Capabilities

None.

## Impact

- Backend, `vacationrental`: mail recognition and PDF reader for the position table, tables for invoices, positions, providers and booking costs (migration), review endpoints; core: a public API to create and delete costs with receipts from modules.
- Frontend: page „Rechnungen“ with the review, inbox result, costs on the booking page.
- End-to-end: an invented invoice mail through the test mail server to confirmed costs.
