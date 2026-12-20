## ADDED Requirements

### Requirement: Secure session cookie
The session cookie MUST be marked `Secure`, so that browsers only send it over HTTPS. Only a test stack on plain http MAY turn this off through `LOGIS_SESSION_COOKIE_SECURE=false`; the default MUST be on.

#### Scenario: Production
- **WHEN** a user signs in through the reverse proxy over HTTPS
- **THEN** the session cookie carries the `Secure` attribute

### Requirement: Web server without root
The web server container MUST run as an unprivileged user and listen on container port 8080; the published host port stays configurable.

#### Scenario: Process user
- **WHEN** an operator checks the processes of the web server container
- **THEN** nginx runs as a non-root user

### Requirement: Calendar feed tokens not logged
Requests to calendar feeds under `/api/ical/` MUST NOT be written to the web server's access log, because the path carries the secret token.

#### Scenario: Subscribed calendar
- **WHEN** a calendar app fetches a feed
- **THEN** the access log contains no line with its token

### Requirement: Dependency updates
The repository MUST configure automated weekly update pull requests for backend, frontend, end-to-end test, GitHub Actions and container image dependencies.

#### Scenario: New patch release
- **WHEN** a dependency publishes a new release
- **THEN** an update pull request is opened within a week
