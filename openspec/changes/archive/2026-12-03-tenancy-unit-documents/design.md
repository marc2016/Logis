# Design

## Context

See proposal.md. Documents live in `core.documents` (`owner_type`, `owner_id`); every owner type is a `DocumentOwnerType` bean deciding read and write. The download endpoint always answers with `Content-Disposition: attachment` and `nosniff`.

## Decisions

### D1: Categories

Column `category VARCHAR(32)` (nullable) in `core.documents`. `DocumentOwnerType.categories()` returns the allowed keys in display order (default: none). Upload takes an optional `category`; with categories the default is the last key (`OTHER`), a key outside the list is rejected; without categories it must be empty. `PATCH /api/documents/{id}` `{category}` changes it with write access. Keys: tenancy `CONTRACT, HANDOVER, CORRESPONDENCE, UTILITY_STATEMENT, OTHER`; unit `PHOTOS, METERS, PLANS, OTHER`. German labels live in the frontend. `Documents.store` gets a category for server documents; utility statement PDFs use `UTILITY_STATEMENT`.

Data migration: a longtermrental migration sets `UTILITY_STATEMENT` for documents of owner type `longtermrental.tenancy` that a utility statement result refers to (`document_id`). Other existing documents keep `NULL`, shown as „Sonstiges“.

### D2: Previews

`GET /api/documents/{id}?inline=true` answers images (`image/jpeg`, `image/png`, `image/webp`) with `Content-Disposition: inline`; everything else stays an attachment. Thumbnails are the image itself, scaled by the browser with `loading="lazy"`; HEIC, which most browsers cannot show, keeps the file icon. A tap opens a dialog with the full image and a download button.

### D3: Unit documents

`UnitDocumentOwner` (`realestate.unit`) in `core/realestate`: read with any effective role on the unit, write with `EDITOR`. `PropertyService.delete` deletes the documents of the units. The property page shows „Dokumente“ below the units, with a unit select for multi-unit properties.

## Risks / Trade-offs

- [Large photos as thumbnails] → lazy loading and a 10 MB limit per file; server-side thumbnails can follow if needed.

## Migration Plan

Nullable column and a data update for utility statement PDFs; nothing else changes. Rollback: older versions ignore the column.
