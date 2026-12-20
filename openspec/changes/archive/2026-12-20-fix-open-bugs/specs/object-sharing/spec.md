# Spec Delta

## MODIFIED Requirements

### Requirement: Roles per object
Every share MUST give a user exactly one of the roles `OWNER`, `EDITOR` or `VIEWER` for an object:
- `VIEWER` SHALL be allowed to read the object and its subordinate data.
- `EDITOR` SHALL additionally be allowed to create, change and delete subordinate data, e.g. the transactions of an account.
- `OWNER` SHALL additionally be allowed to change and archive the object itself and to manage its shares.

The UI SHALL name the roles „Vollzugriff“ (`OWNER`), „Bearbeiten“ (`EDITOR`) and „Lesen“ (`VIEWER`).

Without a share, an object MUST be invisible to a user. It MUST then be treated as nonexistent, i.e. answered with HTTP 404 instead of 403.

#### Scenario: Without a share
- **WHEN** user Bert retrieves an account that is not shared with them
- **THEN** the system responds with HTTP 404, and the account appears in none of their lists

#### Scenario: Viewer may not write
- **WHEN** Bert, as `VIEWER` of an account, tries to create a transaction in it
- **THEN** the system responds with HTTP 403

#### Scenario: Editor may not manage shares
- **WHEN** Bert, as `EDITOR` of an account, tries to invite another user
- **THEN** the system responds with HTTP 403

### Requirement: Change and revoke shares
An `OWNER` SHALL be able to change the role of an existing share and to revoke shares. For a child object such as a unit, the `OWNER`s of its parent object SHALL do this instead. Every user SHALL be able to give up their own share. An object that can have owners MUST always keep at least one `OWNER`; child objects have no owners of their own.

#### Scenario: Revoke a share
- **WHEN** Anna revokes Bert's share
- **THEN** the account is no longer visible to Bert on their next request

#### Scenario: Last owner
- **WHEN** Anna, as the only `OWNER`, tries to change their own role to `VIEWER` or give up their share
- **THEN** the system rejects this with the message „Es muss mindestens einen Benutzer mit Vollzugriff geben“

#### Scenario: Revoke a unit share
- **WHEN** Anna, as `OWNER` of the property, revokes Carla's share on the unit "Whg. 2"
- **THEN** the property and the unit are no longer visible to Carla on their next request, unless Carla has another share on the property or one of its units
