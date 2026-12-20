# Design

## Decisions

### D1: Disabled creator (#25)
`CalendarLinkService.feed` filters on `UserContacts.isActive(createdBy)` before the role check. Disabling keeps the shares, so the role check alone let the link live on. Re-enabling the user makes the link work again, like regaining a share does.

### D2: „nach Personen“ (#24)
The weight of the owner's part was the vacant days of long-term units. It is now all unit-days of the property (`units × days`) minus the tenancy days, so every unit not let long-term counts as one person per day. Marc chose this on 2026-12-20. Garages and other units not let long-term count too, as they do for „je Einheit gleich“.

### D3: Role label (#6)
„Eigentümer“ already names legal entities, so `OWNER` becomes „Vollzugriff“. Only UI text and the message change; the API value stays `OWNER`.

### D4: Row ids (#4)
`financeRowIds` builds the old id and appends a counter for repeats, in a separate module so the component file only exports components.

### D5: Seed (#7)
Tenancies start in January 2025 like the seeded rent transactions. The existing rent transactions become rent payments by setting their source and adding `rent_payments` rows, so the ledger and the rent accounts agree. One payment of EG rechts is removed for arrears. The utility statement stays a draft: settling needs the server's calculation, and the draft shows it with one click.
