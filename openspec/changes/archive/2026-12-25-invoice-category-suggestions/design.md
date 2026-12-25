# Design

## Context

The import writes suggested categories into `service_invoice_positions.category_id`, so a suggestion cannot be told from a choice, and invoices imported earlier never get one. Categories are maintained by admins and can be renamed, moved or archived.

## Goals / Non-Goals

**Goals:**
- Suggestions for first invoices and for invoices already waiting for review.
- A wrong suggestion never becomes a cost without the user confirming it.

**Non-Goals:**
- AI, editable keywords, learning across providers.

## Decisions

### D1: Suggest when reading, store when confirming
The suggestion is computed when an open invoice is read, for positions without stay and without stored category, and returned as `suggestedCategoryId`. The import no longer stores suggestions; `category_id` is written only by „Bestätigen“. This needs no migration and covers existing open invoices. Storing suggestions with a flag was rejected: they would become stale when more invoices are confirmed or categories change. Categories the import stored earlier stay and appear as set.

The server does not apply suggestions itself: confirming still needs a category per position in the request.

### D2: Earlier invoices first
Source are the positions of the provider's confirmed invoices, newest first, only from units the user may edit. The same description wins; else the most similar one. Similarity compares the sets of words without numbers, month names and filler words: shared words divided by all words, at least 0.6. „Hecke geschnitten“ and „Hecke geschnitten Oktober 2026“ match, „Hecke geschnitten“ and „Rasen geschnitten“ do not. A database extension for fuzzy search was rejected as too much for a few dozen rows.

### D3: Keywords for the rest
A fixed list in the code maps words to the names of the default categories, checked in this order: repair and replacement to „Instandhaltung“, „Grundsteuer“, insurance to „Versicherungen“, refuse, garden care, caretaking and utilities to „Nebenkosten“, fees to „Gebühren“. Repair comes first, so „Wasserhahn ersetzt“ is „Instandhaltung“. If no selectable expense category has the name, there is no suggestion.

### D4: Only selectable categories
Archived categories and those of disabled modules are never suggested, since confirming would reject them. `Categories` gets a method that lists the selectable expense categories.

## Risks / Trade-offs

- [A keyword suggests the wrong category] → marked „Vorschlag“, changeable, and nothing is booked before „Bestätigen“; the next invoice follows the user's choice.
- [Renamed default categories get no keyword suggestion] → earlier invoices still work, since they refer to the category itself.
