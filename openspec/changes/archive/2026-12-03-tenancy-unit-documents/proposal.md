# Proposal

## Why

Documents of a tenancy are a flat list of file names: photos have no preview, a contract is hard to find among letters, and documents about the flat itself (condition photos, meter readings, floor plans) can only hang off a tenant.

## What Changes

- **Previews:** images in document lists show as thumbnails and open full size on a tap; other files keep their icon. This applies to every document list.
- **Categories for tenancy documents:** „Mietvertrag“, „Übergabeprotokoll“, „Schriftverkehr“, „Nebenkostenabrechnung“, „Sonstiges“. Chosen on upload, changeable later, list grouped by category. Utility statement PDFs get „Nebenkostenabrechnung“, also the existing ones; other existing documents count as „Sonstiges“.
- **Documents of a unit:** a section „Dokumente“ on the property page for every unit, with the categories „Zustandsfotos“, „Zählerstände“, „Pläne“, „Sonstiges“. Visible with any role on the unit, changed with `EDITOR`; deleted together with the property.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `tenancies`: categories and previews of tenancy documents.
- `properties`: documents of a unit.

## Impact

- Backend, `core/documents`: category column (migration with data migration for utility statement PDFs), categories per owner type, changing the category, inline delivery of images; `core/realestate`: owner type of units.
- Frontend: `DocumentList` with thumbnails, viewer, category select and groups; property page section.
- End-to-end: categories and preview on a tenancy, a document on a unit.
