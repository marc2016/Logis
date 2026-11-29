# Proposal

## Why

Once costs carry their allocation (change `utility-cost-basis`), the owner wants to settle the utilities with each tenant: share of the costs against the advance payments, as a document for the tenant and as an amount in the rent account. This is the second of the two changes and the fourth long-term rental change.

## What Changes

- **Utility statement of a property** for a period (default: the previous calendar year): a draft computed from the allocable costs of the property and its units in that period, with one result per tenancy that overlaps the period.
- **Distribution:**
  - „nach Wohnfläche“: by living area × days rented in the period;
  - „nach Personen“: by occupants × days;
  - „je Einheit gleich“: per long-term unit × days;
  - „umlagefähig“ on a unit: in full to the tenancies of that unit, by days.
  Days without a tenancy (vacancy) and units without long-term usage are the owner's share.
- **Advance payments:** the advance for utilities due by the rent history in the period, prorated by days.
- **Result per tenancy:** share of costs minus advances = additional payment or credit.
- **Draft → „Abrechnen“:** while a draft, it follows the current data and shows missing data (area, occupants). „Abrechnen“ freezes it: each tenant gets a PDF (document of the tenancy) and the result appears in the rent account. A settled statement can be cancelled, which removes its rent account entries and PDFs.

Not part of this change: meter readings, heating cost rules, sending the PDF by mail, changing a settled statement in place.

## Capabilities

### New Capabilities

- `utility-statements`: utility statements of a property, distribution, results per tenancy, PDF.

### Modified Capabilities

- `rent-payments`: the result of a utility statement counts in the rent account.

## Impact

- Backend, module `longtermrental`: tables for statements, their cost lines and results (new migration); calculation; PDF with PDFBox (already a dependency); rent account extended by one-off charges and credits.
- Frontend: page „Nebenkostenabrechnungen“ in the long-term rental, statement page with draft and result per tenancy, entries in the rent account.
- End-to-end: one journey from costs to the settled statement and the tenant's PDF.
