# Proposal

Issue: #59

## Why

„Bestätigen“ on a service invoice stays disabled until every position that is not a stay has a category, and the page does not say so. For the first invoice of a provider all categories are chosen by hand, because Logis only copies them from the same description in the last confirmed invoice.

## What Changes

- Logis suggests categories from all confirmed invoices of the provider, also for similar descriptions.
- Without a match there, keywords such as refuse, garden care or repair lead to a category, also for a first invoice.
- Suggestions are filled in and marked „Vorschlag“. The user can change them and still confirms the invoice.
- The page names how many positions still have no category.
- Invoices that already wait for review get suggestions too.

Not included: asking the AI, editing the keywords in the app, and suggestions for other costs or transactions.

## Capabilities

### New Capabilities

### Modified Capabilities
- `service-invoices`: categories are suggested from all confirmed invoices and from keywords, marked as suggestions, and missing categories are named.

## Impact

- Backend: service invoices in `vacationrental`; `core.ledger` lets modules read the selectable expense categories.
- API: positions of `/api/vacationrental/invoices/{id}` get `suggestedCategoryId`.
- Frontend: invoice page.
- No schema change and no change to stored data.
