## ADDED Requirements

### Requirement: Supported framework releases
The backend MUST run on a release line of its application framework that still receives open-source security updates. Upgrading the framework MUST NOT change stored data, the database schema or the behavior of the API.

#### Scenario: Framework support ends
- **WHEN** open-source support for the framework release line in use ends
- **THEN** the backend is moved to a supported release line before that date or as soon as possible after it

#### Scenario: Existing installation after the upgrade
- **WHEN** an installation with existing data starts the upgraded backend
- **THEN** all migrations run as before, no data is lost and successful API responses have the same JSON as before
