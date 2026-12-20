## MODIFIED Requirements

### Requirement: Rename and archive an agency
A user who may change an agency (see „Changes to an agency“) SHALL be able to rename and archive or restore it. Renaming MUST keep the previous name as a mail name, so that later mails with that name still find the agency. Archived agencies MUST NOT be offered when choosing an agency for a booking, but MUST stay on existing bookings and MUST still be found by their mail names.

#### Scenario: Shorten an imported name
- **WHEN** Anna renames „VVV-Stadt- und Citymarketing Talstadt e.V.“ to „VVV Talstadt“
- **THEN** all its bookings show „VVV Talstadt“, and a later mail naming „VVV-Stadt- und Citymarketing Talstadt e.V.“ is assigned to „VVV Talstadt“

#### Scenario: Archived agency
- **WHEN** Anna archives „Airbnb“
- **THEN** the booking dialog no longer offers it, and existing bookings still show „Airbnb“

## ADDED Requirements

### Requirement: Changes to an agency
Renaming, archiving, restoring, merging and deleting an agency and changing its mail names or contact address MUST only be allowed to a user whose bookings and unit mappings are the only ones using the agency (all its bookings are on units the user can edit, and all its unit mappings are the user's), and to admins in the admin role of a fresh sign-in. A merge MUST be allowed for both agencies. Otherwise the system MUST reject the change with „Der Vermittler wird auch von anderen genutzt und kann nur von einem Admin geändert werden“. The list SHALL say for each agency whether the user may change it, and the edit dialog SHALL show a read-only view with „Dieser Vermittler wird auch von anderen genutzt. Ändern kann ihn nur ein Admin.“ otherwise.

#### Scenario: Agency of one user
- **WHEN** Anna renames an agency that only her bookings use
- **THEN** the agency is renamed

#### Scenario: Agency others use
- **WHEN** Bert tries to rename, merge into or delete an agency that Anna's bookings use
- **THEN** the system rejects this with „Der Vermittler wird auch von anderen genutzt und kann nur von einem Admin geändert werden“

#### Scenario: Admin
- **WHEN** an admin renames an agency used by several users
- **THEN** the agency is renamed
